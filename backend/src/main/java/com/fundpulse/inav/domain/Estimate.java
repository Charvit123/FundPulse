package com.fundpulse.inav.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * The estimated movement of one fund since the previous close. Every share and movement is a fraction, not a percentage.
 *
 * @param reason         only when withheld
 * @param disclosureId   the portfolio that was used, or null when there is none
 * @param movement       null when withheld
 * @param pricedMovement the part of the movement that comes from shares with a usable price. Null when withheld
 * @param coverage       priced share of the equity weight, or null when it was withheld before prices were looked at.
 *                       The same applies to the weights and their basis
 * @param cashWeight     cash and money market, assumed not to move
 * @param otherWeight    everything else, also assumed not to move
 * @param oldestPriceAt  of the prices that were used. Null when none was
 * @param holdings       domestic shares, in the order of the portfolio
 */
public record Estimate(
        Status status,
        WithheldReason reason,
        Long disclosureId,
        BigDecimal movement,
        BigDecimal pricedMovement,
        BigDecimal coverage,
        BigDecimal equityWeight,
        BigDecimal cashWeight,
        BigDecimal otherWeight,
        WeightBasis weightBasis,
        Instant oldestPriceAt,
        Instant newestPriceAt,
        List<EstimatedHolding> holdings) {

    static Estimate withheld(WithheldReason reason, Long disclosureId) {
        return new Estimate(Status.WITHHELD, reason, disclosureId, null, null, null, null, null, null, null, null, null,
                List.of());
    }

    public int priced() {
        return (int) holdings.stream().filter(holding -> holding.problem() == null).count();
    }

    public int unpriced() {
        return holdings.size() - priced();
    }

    public enum Status {
        /** Nearly all of the equity has a usable price. It is still an estimate. */
        COMPLETE,
        PARTIAL,
        WITHHELD
    }

    public enum WeightBasis {
        /** Moved from the disclosure day to the previous close with the prices of both. */
        UPDATED,
        /** As disclosed, because the closes of the disclosure day are not stored. */
        DISCLOSED
    }

    /**
     * One share.
     *
     * @param industry     in the fund house's words, or null when the portfolio gives none
     * @param disclosed    weight as in the portfolio, or null when it gives none
     * @param weight       at the previous close, or null when the portfolio gives none
     * @param price        what was found, also when a problem kept it from being used. The same applies to its time,
     *                     the previous close and the return
     * @param contribution weight times return, or null with a problem
     */
    public record EstimatedHolding(String name, String isin, String symbol, String industry, BigDecimal disclosed,
            BigDecimal weight, BigDecimal price, Instant priceAt, BigDecimal previousClose, BigDecimal stockReturn, BigDecimal contribution,
            HoldingProblem problem) {
    }
}
