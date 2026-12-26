package com.fundpulse.marketdata.api;

import com.fundpulse.sourcing.api.DataProvider;
import java.time.LocalDate;

/**
 * Something that a source says about a security.
 *
 * @param effectiveOn   first day on which it applies
 * @param successorIsin under which the security continues, or null when it was delisted
 */
public record SecurityEvent(String isin, Kind kind, LocalDate effectiveOn, String successorIsin, DataProvider source) {

    public enum Kind {
        /** The same shares have a new ISIN, for example after a split. */
        ISIN_CHANGED,
        /** Holders got shares of another company. */
        MERGED,
        DELISTED
    }
}
