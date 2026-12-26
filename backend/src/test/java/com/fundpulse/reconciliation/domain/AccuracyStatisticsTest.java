package com.fundpulse.reconciliation.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.fundpulse.reconciliation.domain.AccuracyStatistics.Observation;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** The worked examples of ACC-1 in docs/FINANCIAL_CALCULATIONS.md. All values are invented. */
class AccuracyStatisticsTest {

    private static final LocalDate FIRST = LocalDate.of(2027, 1, 1);

    /** Errors of 0.01%, -0.02%, 0.03% and so on to -0.20%, while every NAV moved by 0.105%. */
    @Test
    void summarisesTwentyDays() {
        AccuracyStatistics statistics = AccuracyStatistics.of(days(20));
        assertThat(statistics.comparisons()).isEqualTo(20);
        assertThat(statistics.days()).isEqualTo(20);
        assertThat(statistics.funds()).isEqualTo(1);
        // Halfway between the 10th and the 11th.
        assertThat(statistics.error().median()).isEqualByComparingTo("0.00105");
        // (1 + ... + 20) / 20 = 10.5
        assertThat(statistics.error().mean()).isEqualByComparingTo("0.00105");
        // 95% of 20 is the 19th.
        assertThat(statistics.error().percentile95()).isEqualByComparingTo("0.0019");
        assertThat(statistics.error().largest()).isEqualByComparingTo("0.0020");
        assertThat(statistics.noChange().median()).isEqualByComparingTo("0.00105");
        // Ten pairs of +n and -(n + 1) leave -10 / 20.
        assertThat(statistics.averageSignedError()).isEqualByComparingTo("-0.00005");
        // 1 to 10 are below 10.5.
        assertThat(statistics.closerThanNoChange()).isEqualByComparingTo("0.5");
        assertThat(statistics.averageCoverage()).isEqualByComparingTo("0.96");
        // 1 to 20 days
        assertThat(statistics.averagePortfolioAgeDays()).isEqualByComparingTo("10.5");
    }

    /** Many funds on few days are not enough, because they share the same market. */
    @Test
    void countsDaysAndNotFunds() {
        List<Observation> manyFunds = new ArrayList<>();
        for (long fund = 1; fund <= 100; fund++) {
            for (Observation one : days(19)) {
                manyFunds.add(new Observation(fund, one.day(), one.error(), one.noChangeError(), one.coverage(), 1));
            }
        }
        assertThat(manyFunds).hasSize(1900);
        assertThat(AccuracyStatistics.of(manyFunds)).isNull();
        assertThat(AccuracyStatistics.of(List.of())).isNull();
    }

    @Test
    void doesNotCountATieAsCloser() {
        List<Observation> ties = days(20).stream().map(one -> new Observation(1, one.day(), one.error(),
                one.error().negate(), one.coverage(), 1)).toList();
        assertThat(AccuracyStatistics.of(ties).closerThanNoChange()).isEqualByComparingTo("0");
    }

    private static List<Observation> days(int count) {
        return IntStream.rangeClosed(1, count).mapToObj(n -> new Observation(1, FIRST.plusDays(n),
                new BigDecimal(n % 2 == 1 ? n : -n).movePointLeft(4), new BigDecimal("-0.00105"),
                new BigDecimal("0.96"), n)).toList();
    }
}
