package com.fundpulse.marketdata.api;

import java.time.LocalDate;

/**
 * An event that makes the price of a stock before and after it incomparable.
 *
 * @param exDate      the first day with the changed price, or null for UNREADABLE
 * @param description in the source's words, or null
 */
public record CorporateActionRecord(String isin, LocalDate exDate, Kind kind, String description) {

    public enum Kind {
        DIVIDEND, SPLIT, BONUS, RIGHTS,
        /** Something else. It is treated like a change in the number of shares. */
        OTHER,
        /** The events of this stock could not be read, so it must not be used today. */
        UNREADABLE
    }
}
