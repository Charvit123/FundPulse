package com.fundpulse.ingestion.adapter.upstox;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param instrumentsUrl the public list of stocks. It gets no token
 * @param token          an Analytics Token, which can only read
 * @param timeout        longest time for one request
 * @param requestGap     shortest time between two requests. Upstox allows 500 a minute
 */
@Validated
@ConditionalOnProperty(name = "fundpulse.market-data.provider", havingValue = "UPSTOX")
@ConfigurationProperties("fundpulse.upstox")
record UpstoxSettings(@NotNull URI url, @NotNull URI instrumentsUrl, @NotNull String token, @NotNull Duration timeout,
        @NotNull Duration requestGap) {

    @AssertTrue(message = "FUNDPULSE_UPSTOX_TOKEN must be set to your Analytics Token")
    boolean isTokenSet() {
        return token != null && !token.isBlank() && !token.startsWith("REPLACE_WITH");
    }

    /** The token would be readable on the way over plain HTTP. It is allowed only for a test server on this machine. */
    @AssertTrue(message = "the address must use https")
    boolean isSecure() {
        return url == null || "https".equals(url.getScheme())
                || "http".equals(url.getScheme()) && "127.0.0.1".equals(url.getHost());
    }

    /** Leaves out the token, so that it cannot reach a log. */
    @Override
    public String toString() {
        return "UpstoxSettings[url=" + url + "]";
    }
}
