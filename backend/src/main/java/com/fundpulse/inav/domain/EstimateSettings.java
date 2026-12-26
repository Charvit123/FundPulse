package com.fundpulse.inav.domain;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param enabled  whether the scheduled job runs
 * @param interval how often it looks for new prices. A look without new prices calculates nothing
 */
@Validated
@ConfigurationProperties("fundpulse.indicative-nav")
record EstimateSettings(boolean enabled, @NotNull Duration interval) {
}
