package com.fundpulse.marketdata.api;

/** @param key the provider's token, or symbol/series for end-of-day prices */
public record RejectedPrice(String key, Reason reason) {

    public enum Reason {
        PRICE_NOT_POSITIVE, WRONG_TRADE_DATE, UNKNOWN_SECURITY,
        /** The lowest price of the day is above the highest. */
        INCONSISTENT_RANGE,
        /** The stock is already in the same file. */
        DUPLICATE
    }
}
