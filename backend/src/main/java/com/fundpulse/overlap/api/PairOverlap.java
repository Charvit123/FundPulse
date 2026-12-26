package com.fundpulse.overlap.api;

import com.fundpulse.marketdata.api.SecurityEvent;
import java.math.BigDecimal;
import java.util.List;

/**
 * How much of two disclosed portfolios is the same. The method is in docs/FINANCIAL_CALCULATIONS.md. All weights are
 * fractions of net assets.
 *
 * @param weight         sum of the smaller of the two weights of each Indian share that both hold, or null when a
 *                       portfolio has no shares that could be matched. Cash, debt and foreign shares never count
 * @param firstInCommon  weight of the common shares in the first portfolio, or null like weight
 * @param secondInCommon the same in the second portfolio
 * @param stocks         shares in both portfolios with both weights known, the largest shared weight first
 * @param withoutWeight  shares in both portfolios that do not count, because a weight is not known
 * @param sectorWeight   sum of the smaller of the two weights of each industry name that both have, or null when a
 *                       portfolio names no industries
 * @param sectors        industry names in both portfolios, the largest shared weight first
 */
public record PairOverlap(BigDecimal weight, BigDecimal firstInCommon, BigDecimal secondInCommon,
        List<CommonStock> stocks, int withoutWeight, BigDecimal sectorWeight, List<CommonSector> sectors) {

    /**
     * @param isin   on the later of the two portfolio dates
     * @param name   as in the first portfolio, or else the second. Null when neither has one
     * @param events recorded events without which the two would not have been matched, or that ended the listing
     */
    public record CommonStock(String isin, String name, BigDecimal firstWeight, BigDecimal secondWeight,
            List<SecurityEvent> events) {

        public BigDecimal shared() {
            return firstWeight.min(secondWeight);
        }
    }

    /** @param name as in the first portfolio */
    public record CommonSector(String name, BigDecimal firstWeight, BigDecimal secondWeight) {

        public BigDecimal shared() {
            return firstWeight.min(secondWeight);
        }
    }
}
