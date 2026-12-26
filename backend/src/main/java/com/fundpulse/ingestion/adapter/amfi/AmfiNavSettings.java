package com.fundpulse.ingestion.adapter.amfi;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param timeout    longest time for one attempt, including the download
 * @param retryDelay wait after the first failed attempt. It doubles after each further one
 * @param maxBytes   a larger file is refused
 */
@Validated
@ConditionalOnProperty(name = "fundpulse.official-nav.provider", havingValue = "AMFI")
@ConfigurationProperties("fundpulse.amfi-nav")
record AmfiNavSettings(
        @NotNull URI url, @NotNull Duration timeout, @NotNull Duration retryDelay, @Min(1) int maxBytes) {

    /** Plain HTTP could be changed on the way. It is allowed only for a test server on the same machine. */
    @AssertTrue(message = "the address must use https")
    boolean isSecure() {
        return url == null || "https".equals(url.getScheme())
                || "http".equals(url.getScheme()) && "127.0.0.1".equals(url.getHost());
    }
}
