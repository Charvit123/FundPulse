package com.fundpulse.inav.domain;

import com.fundpulse.holdings.api.AssetClass;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedHolding;
import java.math.BigDecimal;
import java.util.List;

/**
 * What a portfolio consists of, in disclosed weights. Decides whether a method for domestic equity fits it.
 *
 * @param equity       domestic shares held, without short positions
 * @param foreign      gross
 * @param derivatives  gross, so that long and short positions do not cancel out. Includes short positions in shares
 * @param unclassified gross weight of lines whose kind of asset is unknown or "other"
 */
record Exposure(BigDecimal equity, BigDecimal foreign, BigDecimal derivatives, BigDecimal unclassified) {

    /** Assumption A-2 in PRODUCT_REQUIREMENTS.md. */
    private static final BigDecimal MINIMUM_EQUITY = new BigDecimal("0.85");
    private static final BigDecimal MAXIMUM_OTHER = new BigDecimal("0.05");

    static Exposure of(List<DisclosedHolding> holdings) {
        BigDecimal equity = BigDecimal.ZERO;
        BigDecimal foreign = BigDecimal.ZERO;
        BigDecimal derivatives = BigDecimal.ZERO;
        BigDecimal unclassified = BigDecimal.ZERO;
        for (DisclosedHolding holding : holdings) {
            if (holding.weight() == null) {
                continue;
            }
            BigDecimal size = holding.weight().abs();
            switch (holding.assetClass()) {
                case EQUITY -> {
                    if (holding.weight().signum() > 0) {
                        equity = equity.add(size);
                    } else {
                        derivatives = derivatives.add(size);
                    }
                }
                case FOREIGN_EQUITY -> foreign = foreign.add(size);
                case DERIVATIVE -> derivatives = derivatives.add(size);
                case OTHER -> unclassified = unclassified.add(size);
                case null -> unclassified = unclassified.add(size);
                case REIT_INVIT, DEBT, MONEY_MARKET, CASH, MUTUAL_FUND -> {
                    // Limited by the minimum for equity.
                }
            }
        }
        return new Exposure(equity, foreign, derivatives, unclassified);
    }

    /** Null when the method fits. */
    WithheldReason problem() {
        if (foreign.compareTo(MAXIMUM_OTHER) > 0) {
            return WithheldReason.TOO_MUCH_FOREIGN_EQUITY;
        }
        if (derivatives.compareTo(MAXIMUM_OTHER) > 0) {
            return WithheldReason.TOO_MANY_DERIVATIVES;
        }
        if (unclassified.compareTo(MAXIMUM_OTHER) > 0) {
            return WithheldReason.TOO_MUCH_UNCLASSIFIED;
        }
        return equity.compareTo(MINIMUM_EQUITY) < 0 ? WithheldReason.TOO_LITTLE_EQUITY : null;
    }
}
