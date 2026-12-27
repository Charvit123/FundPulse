package com.fundpulse.sourcing.api;

import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Selects one source for fund details, NAVs and portfolios together. */
@Validated
@ConfigurationProperties("fundpulse.fund-data")
public record FundDataProviderSettings(@NotNull Provider provider) {

    public enum Provider {
        /** Switched off. */
        NONE,
        /** BharatStock API. Its free plan is for private use only, so it is refused in staging and production. */
        BHARATSTOCK
    }
}
