package com.fundpulse.sourcing.api;

import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Selects which stock price provider is used. */
@Validated
@ConfigurationProperties("fundpulse.market-data")
public record PriceProviderSettings(@NotNull Provider provider) {

    public enum Provider {
        /** Prices are switched off. */
        NONE,
        /** Invented prices for invented companies. Refused in production. */
        SYNTHETIC,
        /** NSE's licensed one-minute snapshot, delayed by 15 minutes. */
        NSE_SNAPSHOT15,
        /** Upstox market data. For private use only, so it is refused in staging and production. */
        UPSTOX
    }
}
