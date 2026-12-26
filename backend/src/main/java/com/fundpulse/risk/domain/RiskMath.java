package com.fundpulse.risk.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The formulas of RISK-1 in docs/FINANCIAL_CALCULATIONS.md. Returns are weekly fractions, so 0.01 is 1%. Results are per
 * year. An empty result means that the formula would divide by zero.
 */
final class RiskMath {

    static final BigDecimal WEEKS_IN_YEAR = new BigDecimal(52);

    private static final MathContext PRECISION = MathContext.DECIMAL64;

    private RiskMath() {
    }

    /** end / start - 1 */
    static BigDecimal change(BigDecimal start, BigDecimal end) {
        return end.divide(start, PRECISION).subtract(BigDecimal.ONE);
    }

    /** Sample standard deviation x √52. */
    static BigDecimal standardDeviation(List<BigDecimal> returns) {
        return perYear(covariance(returns, returns).sqrt(PRECISION));
    }

    /** Average excess return x 52, divided by the standard deviation of the excess returns per year. */
    static Optional<BigDecimal> sharpe(List<BigDecimal> returns, List<BigDecimal> riskFree) {
        List<BigDecimal> excess = minus(returns, riskFree);
        return divide(mean(excess).multiply(WEEKS_IN_YEAR), standardDeviation(excess));
    }

    /** As the Sharpe ratio, but only weeks below the risk-free rate count as risk. All weeks are in the average. */
    static Optional<BigDecimal> sortino(List<BigDecimal> returns, List<BigDecimal> riskFree) {
        List<BigDecimal> excess = minus(returns, riskFree);
        BigDecimal downside = mean(excess.stream().map(value -> value.min(BigDecimal.ZERO).pow(2)).toList())
                .sqrt(PRECISION);
        return divide(mean(excess).multiply(WEEKS_IN_YEAR), perYear(downside));
    }

    /** Covariance of fund and benchmark, divided by the variance of the benchmark. */
    static Optional<BigDecimal> beta(List<BigDecimal> returns, List<BigDecimal> benchmark) {
        return divide(covariance(returns, benchmark), covariance(benchmark, benchmark));
    }

    /** (average excess return - beta x average excess return of the benchmark) x 52 */
    static Optional<BigDecimal> alpha(
            List<BigDecimal> returns, List<BigDecimal> benchmark, List<BigDecimal> riskFree) {
        return beta(returns, benchmark).map(beta -> mean(minus(returns, riskFree))
                .subtract(beta.multiply(mean(minus(benchmark, riskFree)), PRECISION))
                .multiply(WEEKS_IN_YEAR));
    }

    /** Standard deviation of the weekly differences x √52. */
    static BigDecimal trackingError(List<BigDecimal> returns, List<BigDecimal> benchmark) {
        return standardDeviation(minus(returns, benchmark));
    }

    /** Of a sample, so divided by one less than the number of values. The variance when both lists are equal. */
    private static BigDecimal covariance(List<BigDecimal> one, List<BigDecimal> other) {
        BigDecimal meanOfOne = mean(one);
        BigDecimal meanOfOther = mean(other);
        BigDecimal sum = BigDecimal.ZERO;
        for (int i = 0; i < one.size(); i++) {
            sum = sum.add(one.get(i).subtract(meanOfOne).multiply(other.get(i).subtract(meanOfOther)));
        }
        return sum.divide(BigDecimal.valueOf(one.size() - 1L), PRECISION);
    }

    private static BigDecimal perYear(BigDecimal weeklyDeviation) {
        return weeklyDeviation.multiply(WEEKS_IN_YEAR.sqrt(PRECISION), PRECISION);
    }

    private static BigDecimal mean(List<BigDecimal> values) {
        return values.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(values.size()), PRECISION);
    }

    private static List<BigDecimal> minus(List<BigDecimal> one, List<BigDecimal> other) {
        List<BigDecimal> differences = new ArrayList<>();
        for (int i = 0; i < one.size(); i++) {
            differences.add(one.get(i).subtract(other.get(i)));
        }
        return differences;
    }

    private static Optional<BigDecimal> divide(BigDecimal value, BigDecimal divisor) {
        return divisor.signum() == 0 ? Optional.empty() : Optional.of(value.divide(divisor, PRECISION));
    }
}
