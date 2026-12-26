package com.fundpulse.admin.domain;

import com.fundpulse.admin.domain.AuditLog.Action;
import com.fundpulse.admin.persistence.AccountRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.Semaphore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Checks passwords and one-time codes. A refusal never says what was wrong, so that nobody can find out which accounts
 * exist or are locked.
 */
@Service
public class SignInService {

    static final int ALLOWED_ATTEMPTS = 5;
    static final Duration LOCK = Duration.ofMinutes(15);
    /** bcrypt cannot use more. */
    static final int LONGEST_PASSWORD_BYTES = 72;
    private static final int BCRYPT_STRENGTH = 12;
    /** A password check is slow on purpose. More at the same time could slow down the public pages. */
    private static final int CHECKS_AT_ONCE = 2;

    private static final Logger log = LoggerFactory.getLogger(SignInService.class);

    private final AccountRepository accounts;
    private final CodeSecrets secrets;
    private final AdminSettings settings;
    private final AuditLog audit;
    private final Clock clock;
    private final PasswordEncoder passwords = new BCryptPasswordEncoder(BCRYPT_STRENGTH);
    private final Semaphore checks = new Semaphore(CHECKS_AT_ONCE);
    /** Compared when there is no account, so that the answer takes as long as with one. */
    private final String nobodysHash = passwords.encode("nobody has this password");

    SignInService(AccountRepository accounts, CodeSecrets secrets, AdminSettings settings, AuditLog audit,
            Clock clock) {
        this.accounts = accounts;
        this.secrets = secrets;
        this.settings = settings;
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * @param code can be empty for an account without one-time codes
     * @throws TooManySignInsException when others are being checked at the moment
     */
    public Optional<Session> signIn(String username, String password, String code) {
        if (!checks.tryAcquire()) {
            throw new TooManySignInsException();
        }
        try {
            return check(username.strip().toLowerCase(Locale.ROOT), password, code.replace(" ", ""));
        } finally {
            checks.release();
        }
    }

    private Optional<Session> check(String username, String password, String code) {
        Instant now = clock.instant();
        Account account = accounts.find(username).orElse(null);
        boolean rightPassword = password.getBytes(StandardCharsets.UTF_8).length <= LONGEST_PASSWORD_BYTES
                && passwords.matches(password, account == null ? nobodysHash : account.passwordHash());
        if (account == null || account.disabled()) {
            // The name is left out, because people type passwords into the wrong field.
            log.warn("Refused an admin sign-in without a usable account");
            return Optional.empty();
        }
        if (account.lockedUntil() != null && now.isBefore(account.lockedUntil())) {
            log.warn("Refused an admin sign-in, because the account {} is locked", account.username());
            return Optional.empty();
        }

        CodeCheck codeCheck = checkCode(account, code, now);
        Actor actor = new Actor(account.username(), account.role(), true);
        if (rightPassword && codeCheck.passed() && accounts.accept(account, codeCheck.step(), now)) {
            audit.add(actor, Action.SIGN_IN, null, "DONE", Map.of());
            return Optional.of(new Session(account.id(), account.version(), now));
        }
        boolean locked = accounts.refuse(account, ALLOWED_ATTEMPTS, LOCK, now);
        audit.add(actor, Action.SIGN_IN, null, locked ? "LOCKED" : "REFUSED", Map.of());
        return Optional.empty();
    }

    private CodeCheck checkCode(Account account, String code, Instant now) {
        if (account.codeSecret() == null) {
            if (settings.requireCode()) {
                log.error("The account {} has no one-time codes, which are required here", account.username());
            }
            return new CodeCheck(!settings.requireCode(), null);
        }
        try {
            OptionalLong step = OneTimeCode.matchingStep(secrets.decrypt(account.codeSecret()), code, now);
            return step.isPresent() ? new CodeCheck(true, step.getAsLong()) : new CodeCheck(false, null);
        } catch (IllegalStateException | IllegalArgumentException e) {
            log.error("The one-time code secret of {} cannot be decrypted. Is FUNDPULSE_ADMIN_CODE_KEY the key that "
                    + "it was stored with?", account.username());
            return new CodeCheck(false, null);
        }
    }

    /** The person behind a session, or empty when it has ended or the account has changed since. */
    public Optional<Actor> actorOf(Session session) {
        if (!clock.instant().isBefore(endOf(session))) {
            return Optional.empty();
        }
        return accounts.find(session.accountId())
                .filter(account -> !account.disabled() && account.version() == session.accountVersion())
                .map(account -> new Actor(account.username(), account.role(), true));
    }

    public Instant endOf(Session session) {
        return session.startedAt().plus(settings.sessionLength());
    }

    public void signedOut(Actor actor) {
        audit.done(actor, Action.SIGN_OUT, null, Map.of());
    }

    String hash(String password) {
        return passwords.encode(password);
    }

    private record CodeCheck(boolean passed, Long step) {
    }

    /** Kept on the server. The browser only has a random number for it. */
    public record Session(long accountId, int accountVersion, Instant startedAt) implements java.io.Serializable {
    }

    public static class TooManySignInsException extends RuntimeException {
    }
}
