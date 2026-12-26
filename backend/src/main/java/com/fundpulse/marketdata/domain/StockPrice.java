package com.fundpulse.marketdata.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * The latest stored price of one security.
 *
 * @param previousClose what the provider sent with the price, or null
 * @param earlierClose  newest end-of-day close before the trade date, or null. It can be older than the session before
 */
public record StockPrice(
        String symbol,
        String series,
        String name,
        String isin,
        LocalDate tradeDate,
        Instant sourceTime,
        BigDecimal lastPrice,
        BigDecimal previousClose,
        DailyClose earlierClose,
        Long volume) {

    public record DailyClose(LocalDate date, BigDecimal close) {
    }
}
