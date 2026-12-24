package com.fundpulse.marketdata.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

public final class PriceChange {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private PriceChange() {
    }

    /** Percent change from the previous close, to 4 decimals, or null when there is no previous close. */
    public static BigDecimal percent(BigDecimal lastPrice, BigDecimal previousClose) {
        if (previousClose == null || previousClose.signum() <= 0) {
            return null;
        }
        return lastPrice.subtract(previousClose)
                .multiply(HUNDRED)
                .divide(previousClose, MathContext.DECIMAL64)
                .setScale(4, RoundingMode.HALF_EVEN);
    }
}
