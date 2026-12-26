package com.fundpulse.inav.domain;

import com.fundpulse.inav.domain.Estimate.EstimatedHolding;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * An estimated movement split into its parts, as section 10 of EQ-1 in docs/FINANCIAL_CALCULATIONS.md defines it. The
 * parts are added up again from the stored shares, so an estimate that does not match its shares is noticed. Everything
 * is a fraction, not a percentage.
 *
 * @param priced        shares with a usable price, from the largest rise to the largest fall
 * @param positive      sum of the contributions above zero
 * @param negative      sum of those below zero
 * @param assumed       for the shares without a usable price
 * @param movement      of the estimate
 * @param averageReturn of the priced shares by weight, which is what the others are assumed to have done
 * @param missingWeight of the shares without a usable price, as far as the portfolio gives it
 */
public record Contributions(
        List<EstimatedHolding> priced,
        BigDecimal positive,
        BigDecimal negative,
        BigDecimal assumed,
        BigDecimal movement,
        BigDecimal averageReturn,
        BigDecimal missingWeight) {

    private static final int STORED_DECIMALS = 10;
    /** For each share, and once more for the figures of the estimate. */
    private static final BigDecimal TOLERANCE = BigDecimal.ONE.movePointLeft(STORED_DECIMALS);

    /** @param estimate with a movement, so not a withheld one */
    static Contributions of(Estimate estimate, List<EstimatedHolding> holdings) {
        List<EstimatedHolding> priced = holdings.stream()
                .filter(holding -> holding.problem() == null)
                .sorted(Comparator.comparing(EstimatedHolding::contribution).reversed())
                .toList();
        BigDecimal positive = sum(priced.stream().map(EstimatedHolding::contribution).filter(c -> c.signum() > 0));
        BigDecimal negative = sum(priced.stream().map(EstimatedHolding::contribution).filter(c -> c.signum() < 0));
        BigDecimal contributed = positive.add(negative);
        BigDecimal assumed = contributed.divide(estimate.coverage(), MathContext.DECIMAL128).subtract(contributed)
                .setScale(STORED_DECIMALS, RoundingMode.HALF_EVEN);
        BigDecimal pricedWeight = sum(priced.stream().map(EstimatedHolding::weight));
        BigDecimal averageReturn = pricedWeight.signum() == 0 ? null
                : contributed.divide(pricedWeight, MathContext.DECIMAL128);
        BigDecimal missingWeight = sum(missing(holdings).stream().map(EstimatedHolding::weight)
                .filter(Objects::nonNull));
        return new Contributions(priced, positive, negative, assumed, estimate.movement(), averageReturn, missingWeight);
    }

    /** Shares without a usable price, the largest weight first and those without a weight last. */
    static List<EstimatedHolding> missing(List<EstimatedHolding> holdings) {
        return holdings.stream()
                .filter(holding -> holding.problem() != null)
                .sorted(Comparator.comparing(EstimatedHolding::weight,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    public BigDecimal total() {
        return positive.add(negative).add(assumed);
    }

    public BigDecimal difference() {
        return total().subtract(movement);
    }

    /** Only the rounding of the stored figures to 10 decimals can cause a difference. */
    public BigDecimal tolerance() {
        return TOLERANCE.multiply(BigDecimal.valueOf(priced.size() + 1L));
    }

    public boolean reconciles() {
        return !priced.isEmpty() && difference().abs().compareTo(tolerance()) <= 0;
    }

    /** The largest rises, at most as many as given. A share that did not move is in neither list. */
    public List<EstimatedHolding> topPositive(int limit) {
        return priced.stream().filter(holding -> holding.contribution().signum() > 0).limit(limit).toList();
    }

    /** The largest falls, the largest first. */
    public List<EstimatedHolding> topNegative(int limit) {
        return priced.reversed().stream().filter(holding -> holding.contribution().signum() < 0).limit(limit).toList();
    }

    /** The priced shares that are in neither list of the given length. */
    public Others others(int limit) {
        List<EstimatedHolding> rises = topPositive(limit);
        List<EstimatedHolding> falls = topNegative(limit);
        BigDecimal listed = sum(Stream.concat(rises.stream(), falls.stream()).map(EstimatedHolding::contribution));
        return new Others(priced.size() - rises.size() - falls.size(), positive.add(negative).subtract(listed));
    }

    private static BigDecimal sum(Stream<BigDecimal> values) {
        return values.reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public record Others(int holdings, BigDecimal contribution) {
    }
}
