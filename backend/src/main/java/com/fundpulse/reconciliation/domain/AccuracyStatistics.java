package com.fundpulse.reconciliation.domain;

import com.fundpulse.shared.api.Median;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;

/**
 * Error figures over many comparisons, as method ACC-1 in docs/FINANCIAL_CALCULATIONS.md defines them. Each fund and day
 * counts the same. All are fractions, apart from the counts and averagePortfolioAgeDays.
 *
 * @param comparisons         funds times days
 * @param days                different trading days. Funds of one day share the same market, so days count, not funds
 * @param error               sizes of the errors, without their sign
 * @param noChange            the same for a forecast that no NAV moves, over the same funds and days
 * @param averageSignedError  above zero when the estimates were too high on average
 * @param closerThanNoChange  share of the comparisons in which the estimate was strictly closer
 */
public record AccuracyStatistics(int comparisons, int days, int funds, ErrorSize error, ErrorSize noChange,
        BigDecimal averageSignedError, BigDecimal closerThanNoChange, BigDecimal averageCoverage,
        BigDecimal averagePortfolioAgeDays) {

    /**
     * With fewer than 20 values, the 95th percentile is simply the largest one. It is also about one month of trading.
     */
    public static final int MINIMUM_DAYS = 20;

    private static final MathContext PRECISION = MathContext.DECIMAL128;

    /** Null when the comparisons are from too few days to say anything. */
    static AccuracyStatistics of(Collection<Observation> observations) {
        int days = (int) observations.stream().map(Observation::day).distinct().count();
        if (days < MINIMUM_DAYS) {
            return null;
        }
        long closer = observations.stream()
                .filter(one -> one.error().abs().compareTo(one.noChangeError().abs()) < 0).count();
        return new AccuracyStatistics(observations.size(), days,
                (int) observations.stream().map(Observation::planId).distinct().count(),
                ErrorSize.of(observations.stream().map(one -> one.error().abs()).toList()),
                ErrorSize.of(observations.stream().map(one -> one.noChangeError().abs()).toList()),
                mean(observations, Observation::error),
                BigDecimal.valueOf(closer).divide(BigDecimal.valueOf(observations.size()), PRECISION),
                mean(observations, Observation::coverage),
                mean(observations, one -> BigDecimal.valueOf(one.portfolioAgeDays())));
    }

    private static <T> BigDecimal mean(Collection<T> values, Function<T, BigDecimal> value) {
        return values.stream().map(value).reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(values.size()), PRECISION);
    }

    /**
     * @param error         of the estimate, with its sign
     * @param noChangeError of the forecast that the NAV stays the same
     */
    record Observation(long planId, LocalDate day, BigDecimal error, BigDecimal noChangeError, BigDecimal coverage,
            int portfolioAgeDays) {
    }

    /** @param percentile95 the smallest value that at least 95% of all values do not exceed (nearest rank) */
    public record ErrorSize(BigDecimal median, BigDecimal mean, BigDecimal percentile95, BigDecimal largest) {

        private static ErrorSize of(List<BigDecimal> sizes) {
            List<BigDecimal> sorted = sizes.stream().sorted().toList();
            // ceil(0.95 n) in whole numbers
            int rank = (sorted.size() * 95 + 99) / 100;
            return new ErrorSize(Median.of(sorted), AccuracyStatistics.mean(sorted, Function.identity()),
                    sorted.get(rank - 1), sorted.getLast());
        }
    }
}
