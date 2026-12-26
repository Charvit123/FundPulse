package com.fundpulse.marketdata.domain;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** @param stockStaleAfter how far one stock's price may be behind the newest price of the feed */
@Validated
@ConfigurationProperties("fundpulse.price-freshness")
record FreshnessSettings(@NotNull @DurationMin(minutes = 1) Duration stockStaleAfter) {
}
