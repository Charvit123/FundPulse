package com.fundpulse.admin.domain;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.regex.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The two secrets are checked here and not with annotations, because a failed annotation prints the value.
 *
 * @param token         secret for scripts, sent with each request. Empty switches this way in off
 * @param codeKey       encrypts the secrets of the one-time codes. Empty when no account uses them
 * @param requireCode   whether an account without one-time codes is refused
 * @param secureCookies whether browsers may send the cookies only over HTTPS
 * @param sessionLength a session ends after this time, also when it is in use
 * @param shortestPassword fewest characters of a new password. Never less than 8
 */
@Validated
@ConfigurationProperties("fundpulse.admin")
public record AdminSettings(String token, String codeKey, boolean requireCode, boolean secureCookies,
        @NotNull Duration sessionLength, @Min(8) int shortestPassword) {

    private static final Pattern SECRET = Pattern.compile("|[\\x21-\\x7E]{32,200}");

    public AdminSettings {
        requireSecret("FUNDPULSE_ADMIN_TOKEN", token);
        requireSecret("FUNDPULSE_ADMIN_CODE_KEY", codeKey);
    }

    private static void requireSecret(String variable, String value) {
        if (value == null || !SECRET.matcher(value).matches()) {
            throw new IllegalArgumentException(variable + " must be empty or have 32 to 200 visible characters");
        }
    }

    /** Keeps the secrets out of logs and error messages. */
    @Override
    public String toString() {
        return "AdminSettings[token=" + (token.isEmpty() ? "none" : "set") + ", codeKey="
                + (codeKey.isEmpty() ? "none" : "set") + "]";
    }
}
