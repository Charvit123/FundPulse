package com.fundpulse.reconciliation.domain;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param keepFor how long one calculation over all funds serves all visitors. Together with the minute that browsers
 *                may keep an answer, this is how long withdrawn data can stay visible
 */
@Validated
@ConfigurationProperties("fundpulse.accuracy")
record AccuracySettings(@NotNull Duration keepFor) {
}
