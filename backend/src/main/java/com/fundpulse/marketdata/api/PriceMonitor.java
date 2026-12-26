package com.fundpulse.marketdata.api;

import java.time.Instant;
import java.time.LocalDate;

/** The state of the stored prices, for operators. It ignores display rights, so it must not be published. */
public interface PriceMonitor {

    Snapshot snapshot(String providerCode);

    /**
     * @param securitiesListedOn date of the newest security list, or null
     * @param listed             securities in that list
     * @param withoutIsin        listed securities that cannot be matched with fund holdings
     * @param neverPriced        listed securities without any price
     * @param stale              listed securities whose price is much older than the feed's newest one
     * @param latestDailyDate    newest day with end-of-day prices, or null
     */
    record Snapshot(FreshnessStatus status, Instant pricesAsOf, Instant receivedAt, LocalDate securitiesListedOn,
                    long listed, long withoutIsin, long neverPriced, long stale, LocalDate latestDailyDate) {
    }
}
