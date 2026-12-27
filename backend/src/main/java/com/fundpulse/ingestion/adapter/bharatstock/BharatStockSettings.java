package com.fundpulse.ingestion.adapter.bharatstock;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** @param timeout longest time for one request */
@Validated
@ConditionalOnProperty(name = "fundpulse.fund-data.provider", havingValue = "BHARATSTOCK")
@ConfigurationProperties("fundpulse.bharatstock")
record BharatStockSettings(@NotNull URI url, @NotNull String apiKey, @NotNull Duration timeout) {

    @AssertTrue(message = "FUNDPULSE_BHARATSTOCK_API_KEY must be set to your key")
    boolean isKeySet() {
        return apiKey != null && !apiKey.isBlank() && !apiKey.startsWith("REPLACE_WITH");
    }

    /** The key would be readable on the way over plain HTTP. It is allowed only for a test server on the same machine. */
    @AssertTrue(message = "the address must use https")
    boolean isSecure() {
        return url == null || "https".equals(url.getScheme())
                || "http".equals(url.getScheme()) && "127.0.0.1".equals(url.getHost());
    }

    /** Leaves out the key, so that it cannot reach a log. */
    @Override
    public String toString() {
        return "BharatStockSettings[url=" + url + "]";
    }
}
