package com.fundpulse.marketdata.api;

import com.fundpulse.sourcing.api.DataProvider;
import java.time.Instant;

/** The state of the active price source, as the public may see it. */
public interface PriceFeed {

    FeedStatus status();

    /**
     * @param provider          null when none is configured
     * @param unavailableReason such as "NO_PRICES_RECEIVED". Null unless the status is UNAVAILABLE
     * @param pricesAsOf        newest price time of the provider, or null when unavailable
     * @param receivedAt        null when unavailable
     */
    record FeedStatus(DataProvider provider, FreshnessStatus status, String unavailableReason, Instant pricesAsOf,
            Instant receivedAt) {
    }
}
