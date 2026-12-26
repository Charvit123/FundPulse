package com.fundpulse.marketdata.api;

/** The ISIN of a stock that the price provider knows only by symbol and series. */
public record IsinRecord(String symbol, String series, String isin) {
}
