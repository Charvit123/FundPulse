package com.fundpulse.marketdata.api;

import java.math.BigDecimal;

/**
 * One stock's official figures for a whole trading day, in rupees and not adjusted for corporate actions.
 *
 * @param open          null when the provider gives none; the same applies to high, low, previousClose and volume
 * @param previousClose close of the session before, as the provider states it
 */
public record DailyPriceRecord(
        String symbol,
        String series,
        BigDecimal open,
        BigDecimal high,
        BigDecimal low,
        BigDecimal close,
        BigDecimal previousClose,
        Long volume) {

    public String key() {
        return symbol + "/" + series;
    }
}
