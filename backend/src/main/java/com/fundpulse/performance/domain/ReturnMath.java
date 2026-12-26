package com.fundpulse.performance.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.List;

/** The formulas of docs/FINANCIAL_CALCULATIONS.md. Returns are fractions, so 0.05 is 5%. */
final class ReturnMath {

    private static final MathContext PRECISION = MathContext.DECIMAL64;
    private static final double DAYS_IN_YEAR = 365.0;

    private ReturnMath() {
    }

    /** end / start - 1 */
    static BigDecimal absolute(BigDecimal start, BigDecimal end) {
        return end.divide(start, PRECISION).subtract(BigDecimal.ONE);
    }

    /**
     * (end / start) ^ (365 / days) - 1
     *
     * <p>BigDecimal has no fractional powers, so the ratio is a double here. That is accurate to about 15 digits,
     * far more than the 4 decimals of a published percentage.
     */
    static BigDecimal annualised(BigDecimal start, BigDecimal end, long days) {
        double growth = Math.pow(end.divide(start, PRECISION).doubleValue(), DAYS_IN_YEAR / days);
        return new BigDecimal(growth, PRECISION).subtract(BigDecimal.ONE);
    }

    /** @param sorted not empty. With an even count, the median is halfway between the two middle values */
    static BigDecimal median(List<BigDecimal> sorted) {
        int middle = sorted.size() / 2;
        return sorted.size() % 2 == 1 ? sorted.get(middle)
                : sorted.get(middle - 1).add(sorted.get(middle)).divide(BigDecimal.TWO, PRECISION);
    }

    /** For display only: a percentage with 4 decimals, rounded half to even. */
    static BigDecimal percent(BigDecimal fraction) {
        return fraction.movePointRight(2).setScale(4, RoundingMode.HALF_EVEN);
    }
}
