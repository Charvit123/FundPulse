package com.fundpulse.ingestion.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param enabled whether the scheduled job runs
 * @param funds   exact names of the funds to follow. Ten need about 20 requests a day, which fits a limit of 40
 */
@Validated
@ConfigurationProperties("fundpulse.fund-data-ingestion")
record FundDataIngestionSettings(boolean enabled, @NotNull @Size(max = 10) List<@NotBlank String> funds) {
}
