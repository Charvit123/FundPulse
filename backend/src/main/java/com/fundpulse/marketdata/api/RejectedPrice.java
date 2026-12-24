package com.fundpulse.marketdata.api;

public record RejectedPrice(String token, Reason reason) {

    public enum Reason {
        PRICE_NOT_POSITIVE, WRONG_TRADE_DATE, UNKNOWN_SECURITY
    }
}
