package com.fundpulse.ingestion.domain;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param enabled            whether the scheduled jobs run
 * @param interval           time between the end of one run and the start of the next
 * @param marketHoursOnly    false lets the synthetic feed produce prices at any time during development
 * @param failuresBeforeWait after this many failed runs in a row the schedule waits
 * @param waitAfterFailures  how long it then waits after each further failure
 */
@Validated
@ConfigurationProperties("fundpulse.price-ingestion")
record PriceIngestionSettings(boolean enabled, @NotNull Duration interval, boolean marketHoursOnly,
        @Min(1) int failuresBeforeWait, @NotNull Duration waitAfterFailures) {
}
