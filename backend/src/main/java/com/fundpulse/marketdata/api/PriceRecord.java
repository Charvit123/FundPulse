package com.fundpulse.marketdata.api;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * One observed stock price in rupees.
 *
 * @param sourceTime    the time the provider gives for the price, not when FundPulse received it
 * @param previousClose official close of the previous session, or null when the provider does not supply it
 */
public record PriceRecord(
        String token,
        Instant sourceTime,
        BigDecimal lastPrice,
        BigDecimal previousClose,
        Long volume) {
}
