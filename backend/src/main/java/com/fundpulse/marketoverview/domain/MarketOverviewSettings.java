package com.fundpulse.marketoverview.domain;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param keepFor how long one calculation serves all visitors. Together with the 30 seconds that browsers may keep an
 *                answer, this is how long withdrawn data can stay visible
 */
@Validated
@ConfigurationProperties("fundpulse.market-overview")
record MarketOverviewSettings(@NotNull Duration keepFor) {
}
