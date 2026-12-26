package com.fundpulse.sourcing.api;

import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Selects the source of official NAVs. There is no invented source, so none can be mistaken for an official NAV. */
@Validated
@ConfigurationProperties("fundpulse.official-nav")
public record NavProviderSettings(@NotNull Provider provider) {

    public enum Provider {
        /** NAV ingestion is switched off. */
        NONE,
        /** AMFI's daily NAV file. Needs AMFI's written permission. */
        AMFI
    }
}
