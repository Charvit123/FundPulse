package com.fundpulse.marketdata.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** The latest stored price of one security. */
public record StockPrice(
        String symbol,
        String series,
        String name,
        String isin,
        LocalDate tradeDate,
        Instant sourceTime,
        BigDecimal lastPrice,
        BigDecimal previousClose,
        Long volume) {
}
