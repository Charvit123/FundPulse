package com.fundpulse.inav.domain;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param enabled  whether the scheduled job runs
 * @param interval how often it looks for new prices. A look without new prices calculates nothing
 * @param showUnverified shows estimates from real data before the accuracy check, marked as unverified. Only for one's
 *                 own computer: a server refuses to start with it
 */
@Validated
@ConfigurationProperties("fundpulse.indicative-nav")
record EstimateSettings(boolean enabled, @NotNull Duration interval, boolean showUnverified) {
}
