package com.fundpulse.reconciliation.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * One estimate beside the official NAV of the same day. Method ACC-1 in docs/FINANCIAL_CALCULATIONS.md. NAVs and
 * signedError are rupees per unit, the rest are fractions. An error above zero means that the estimate was too high.
 *
 * @param indicativeNav   the base moved by the estimate, rounded to 4 decimals like the figure on the site
 * @param officialChange  of the official NAV since the base
 * @param percentageError signedError divided by the official NAV
 * @param noChangeError   the same error for a forecast that the NAV stays at the base
 */
public record NavComparison(BigDecimal indicativeNav, BigDecimal officialChange, BigDecimal signedError,
        BigDecimal percentageError, BigDecimal noChangeError) {

    public static final String VERSION = "ACC-1";

    private static final int NAV_DECIMALS = 4;
    private static final int FRACTION_DECIMALS = 10;
    private static final MathContext PRECISION = MathContext.DECIMAL128;

    static NavComparison of(BigDecimal baseNav, BigDecimal movement, BigDecimal officialNav) {
        BigDecimal indicative = baseNav.multiply(BigDecimal.ONE.add(movement))
                .setScale(NAV_DECIMALS, RoundingMode.HALF_EVEN);
        BigDecimal error = indicative.subtract(officialNav);
        return new NavComparison(indicative, fraction(officialNav.subtract(baseNav), baseNav), error,
                fraction(error, officialNav), fraction(baseNav.subtract(officialNav), officialNav));
    }

    private static BigDecimal fraction(BigDecimal part, BigDecimal whole) {
        return part.divide(whole, PRECISION).setScale(FRACTION_DECIMALS, RoundingMode.HALF_EVEN);
    }
}
