package com.fundpulse.marketdata.domain;

public enum FreshnessStatus {
    /** As recent as a feed without a delay allows. */
    CURRENT,
    /** As recent as a feed with a known delay allows. */
    DELAYED,
    /** Older than it should be. Not usable for an estimate. */
    STALE,
    /** Never received, switched off, or not licensed for display. */
    UNAVAILABLE
}
