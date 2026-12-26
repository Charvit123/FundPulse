package com.fundpulse.admin.domain;

import com.fundpulse.admin.domain.AuditLog.Action;
import com.fundpulse.admin.persistence.AccountRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The only way to make, change or disable an account, as docs/OPERATIONS.md describes. It needs access to the server's
 * settings and database, and the application ends after it.
 */
@Component
@Profile(AccountCommand.PROFILE)
class AccountCommand implements ApplicationRunner {

    static final String PROFILE = "admin-account";
    static final int SHORTEST_PASSWORD = 14;

    private static final String PREFIX = "FUNDPULSE_ADMIN_ACCOUNT_";
    private static final Pattern USERNAME = Pattern.compile("[a-z0-9][a-z0-9._-]{2,39}");
    private static final Set<String> RESERVED = Set.of(Actor.TOKEN.name(), Actor.COMMAND.name());

    private static final Logger log = LoggerFactory.getLogger(AccountCommand.class);

    private final Environment environment;
    private final AccountRepository accounts;
    private final SignInService signIns;
    private final CodeSecrets secrets;
    private final AdminSettings settings;
    private final AuditLog audit;
    private final TransactionTemplate transaction;
    private final Clock clock;

    AccountCommand(Environment environment, AccountRepository accounts, SignInService signIns, CodeSecrets secrets,
            AdminSettings settings, AuditLog audit, TransactionTemplate transaction, Clock clock) {
        this.environment = environment;
        this.accounts = accounts;
        this.signIns = signIns;
        this.secrets = secrets;
        this.settings = settings;
        this.audit = audit;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        String username = value("USERNAME");
        require(USERNAME.matcher(username).matches() && !RESERVED.contains(username),
                "USERNAME", "must have 3 to 40 small letters, digits, dots, hyphens or underscores");
        switch (value("ACTION")) {
            case "SAVE" -> save(username);
            case "DISABLE" -> disable(username);
            default -> throw invalid("ACTION", "must be SAVE or DISABLE");
        }
    }

    private void save(String username) {
        String roleName = value("ROLE");
        require(roleName.equals("VIEWER") || roleName.equals("OPERATOR"), "ROLE", "must be VIEWER or OPERATOR");
        Role role = Role.valueOf(roleName);
        String password = value("PASSWORD");
        require(password.length() >= SHORTEST_PASSWORD && password.getBytes(StandardCharsets.UTF_8).length
                        <= SignInService.LONGEST_PASSWORD_BYTES && !password.startsWith("REPLACE_WITH"),
                "PASSWORD", "must have " + SHORTEST_PASSWORD + " to " + SignInService.LONGEST_PASSWORD_BYTES
                        + " characters");
        String codeSecret = value("CODE_SECRET");
        require(!codeSecret.isEmpty() || !settings.requireCode(), "CODE_SECRET", "is needed in this environment");
        if (!codeSecret.isEmpty() && !secrets.available()) {
            throw new IllegalArgumentException("FUNDPULSE_ADMIN_CODE_KEY is needed to store one-time codes");
        }

        String hash = signIns.hash(password);
        String encrypted = codeSecret.isEmpty() ? null : secrets.encrypt(OneTimeCode.readSecret(codeSecret));
        transaction.executeWithoutResult(status -> {
            Account before = accounts.find(username).orElse(null);
            accounts.save(username, role, hash, encrypted, clock.instant());
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("existed", before != null);
            if (before != null) {
                details.put("roleBefore", before.role());
            }
            details.put("role", role);
            details.put("oneTimeCodes", encrypted != null);
            audit.done(Actor.COMMAND, Action.SAVE_ACCOUNT, username, details);
        });
        log.info("The account {} is ready, with the role {}", username, role);
    }

    private void disable(String username) {
        transaction.executeWithoutResult(status -> {
            if (accounts.find(username).isEmpty()) {
                throw invalid("USERNAME", "does not exist");
            }
            accounts.disable(username, clock.instant());
            audit.done(Actor.COMMAND, Action.DISABLE_ACCOUNT, username, Map.of());
        });
        log.info("The account {} is disabled, and its sessions have ended", username);
    }

    private String value(String name) {
        return environment.getProperty(PREFIX + name, "");
    }

    private static void require(boolean condition, String name, String problem) {
        if (!condition) {
            throw invalid(name, problem);
        }
    }

    /** Never repeats the value, which could be a password. */
    private static IllegalArgumentException invalid(String name, String problem) {
        return new IllegalArgumentException(PREFIX + name + " " + problem);
    }
}
