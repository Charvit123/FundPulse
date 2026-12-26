package com.fundpulse.risk.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;

/** Worked out by hand, like the examples of RISK-1 in docs/FINANCIAL_CALCULATIONS.md. √52 = 7.2111026. */
class RiskMathTest {

    /** The average is 1%, and the differences from it are 0, -2, 2 and 0 points. */
    private static final List<BigDecimal> FUND = percents("1", "-1", "3", "1");
    private static final List<BigDecimal> NOTHING = percents("0", "0", "0", "0");

    @Test
    void standardDeviationOfASample() {
        // √(8 / 3) = 1.6329932 points a week, x 7.2111026
        expect(RiskMath.standardDeviation(FUND), "0.1177568");
        expect(RiskMath.standardDeviation(percents("2", "2", "2")), "0");
    }

    @Test
    void sharpeIsTheExcessReturnForEachPointOfDeviation() {
        // 1% x 52 = 52%, and 52 / 11.77568
        expect(RiskMath.sharpe(FUND, NOTHING).orElseThrow(), "4.4158804");
        // A constant rate lowers the average and leaves the deviation: 26 / 11.77568
        expect(RiskMath.sharpe(FUND, percents("0.5", "0.5", "0.5", "0.5")).orElseThrow(), "2.2079402");
    }

    @Test
    void sortinoCountsOnlyWeeksBelowTheRiskFreeRateButDividesByAllWeeks() {
        // √((0 + 1 + 0 + 0) / 4) = 0.5 points a week = 3.6055513% a year, and 52 / 3.6055513
        expect(RiskMath.sortino(FUND, NOTHING).orElseThrow(), "14.4222051");
    }

    @Test
    void betaAndAlphaSeparateTheMarketFromTheRest() {
        List<BigDecimal> benchmark = percents("1", "-1", "2", "-2");
        List<BigDecimal> twice = percents("2", "-2", "4", "-4");
        expect(RiskMath.beta(twice, benchmark).orElseThrow(), "2");
        expect(RiskMath.alpha(twice, benchmark, NOTHING).orElseThrow(), "0");
        // The differences equal the benchmark: √(10 / 3) = 1.8257419 points a week, x 7.2111026
        expect(RiskMath.trackingError(twice, benchmark), "0.1316561");

        // Always one point better: 1% x 52 a year, without any variation of the difference.
        List<BigDecimal> better = percents("2", "0", "3", "-1");
        expect(RiskMath.beta(better, benchmark).orElseThrow(), "1");
        expect(RiskMath.alpha(better, benchmark, NOTHING).orElseThrow(), "0.52");
        expect(RiskMath.trackingError(better, benchmark), "0");
    }

    /** With a beta of 2 and a benchmark that earns 0 on average: (0 - 0.1) - 2 x (0 - 0.1) = 0.1 points a week. */
    @Test
    void alphaComparesExcessReturns() {
        expect(RiskMath.alpha(percents("2", "-2", "4", "-4"), percents("1", "-1", "2", "-2"),
                percents("0.1", "0.1", "0.1", "0.1")).orElseThrow(), "0.052");
    }

    @Test
    void givesNothingWhenItWouldDivideByZero() {
        List<BigDecimal> steady = percents("1", "1", "1", "1");
        assertThat(RiskMath.sharpe(steady, NOTHING)).isEmpty();
        assertThat(RiskMath.sortino(steady, NOTHING)).isEmpty();
        assertThat(RiskMath.beta(FUND, steady)).isEmpty();
        assertThat(RiskMath.alpha(FUND, steady, NOTHING)).isEmpty();
    }

    private static List<BigDecimal> percents(String... values) {
        return Arrays.stream(values).map(value -> new BigDecimal(value).movePointLeft(2)).toList();
    }

    private static void expect(BigDecimal actual, String expected) {
        assertThat(actual).isCloseTo(new BigDecimal(expected), Offset.offset(new BigDecimal("0.0000001")));
    }
}
