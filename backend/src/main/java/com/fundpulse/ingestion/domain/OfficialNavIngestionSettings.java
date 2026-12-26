package com.fundpulse.ingestion.domain;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param enabled           whether the scheduled job runs
 * @param maxRowDropPercent how much shorter than the last one a file may be
 */
@Validated
@ConfigurationProperties("fundpulse.official-nav-ingestion")
record OfficialNavIngestionSettings(boolean enabled, @Min(0) @Max(100) int maxRowDropPercent) {
}
