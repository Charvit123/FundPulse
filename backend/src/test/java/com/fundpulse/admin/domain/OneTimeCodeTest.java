package com.fundpulse.admin.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class OneTimeCodeTest {

    private static final byte[] SECRET = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);

    /** Appendix B of RFC 6238 for SHA-1. Its codes have 8 digits, and the last 6 of them are the 6-digit code. */
    @ParameterizedTest
    @CsvSource({"59, 287082", "1111111109, 081804", "1111111111, 050471", "1234567890, 005924",
            "2000000000, 279037", "20000000000, 353130"})
    void givesTheCodesOfTheStandard(long second, String code) {
        assertThat(OneTimeCode.at(SECRET, second / 30)).isEqualTo(code);
        assertThat(OneTimeCode.matchingStep(SECRET, code, Instant.ofEpochSecond(second))).hasValue(second / 30);
    }

    @Test
    void acceptsOneStepOfClockDifferenceAndNoMore() {
        Instant now = Instant.ofEpochSecond(30 * 100);
        for (long step = 99; step <= 101; step++) {
            assertThat(OneTimeCode.matchingStep(SECRET, OneTimeCode.at(SECRET, step), now)).hasValue(step);
        }
        assertThat(OneTimeCode.matchingStep(SECRET, OneTimeCode.at(SECRET, 98), now)).isEmpty();
        assertThat(OneTimeCode.matchingStep(SECRET, OneTimeCode.at(SECRET, 102), now)).isEmpty();
        assertThat(OneTimeCode.matchingStep(SECRET, "", now)).isEmpty();
    }

    @Test
    void readsBase32AsAuthenticatorAppsWriteIt() {
        assertThat(OneTimeCode.readSecret("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ")).isEqualTo(SECRET);
        assertThat(OneTimeCode.readSecret("gezd gnbv gy3t qojq gezd gnbv gy3t qojq")).isEqualTo(SECRET);
    }

    @ParameterizedTest
    @ValueSource(strings = {"GEZDGNBVGY3TQOJQ", "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJ1", "REPLACE_WITH_BASE32_SECRET_VALUE"})
    void refusesAnUnusableSecretWithoutRepeatingIt(String secret) {
        assertThatThrownBy(() -> OneTimeCode.readSecret(secret)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining(secret);
    }
}
