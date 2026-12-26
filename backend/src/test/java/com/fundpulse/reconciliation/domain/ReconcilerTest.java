package com.fundpulse.reconciliation.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.inav.api.FinishedEstimates.FinishedEstimate;
import com.fundpulse.officialnav.api.NavPoint;
import com.fundpulse.reconciliation.domain.Reconciler.Plan;
import com.fundpulse.sourcing.api.DataProvider;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The worked examples of ACC-1 in docs/FINANCIAL_CALCULATIONS.md. All values are invented. */
class ReconcilerTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 24);
    private static final LocalDate BEFORE = LocalDate.of(2026, 12, 23);
    /** 09:15 to 15:30, and the closing auction to 15:40. */
    private static final TradingSession SESSION = new TradingSession(DAY, Instant.parse("2026-12-24T03:45:00Z"),
            Instant.parse("2026-12-24T10:00:00Z"), Instant.parse("2026-12-24T10:10:00Z"));
    private static final String AT_THE_END = "2026-12-24T10:10:00Z";
    private static final Set<String> ALL = Set.of("PRICES", "PORTFOLIOS", "NAVS");

    @ParameterizedTest(name = "{0} moved by {1} against {2}")
    @CsvSource({
            // 100 x 1.005 = 100.50 against 100.40: 0.10 too high, 0.10 / 100.40. No change: -0.40 / 100.40.
            "100, 0.005, 100.40, 100.5000, 0.0040000000, 0.1000, 0.0009960159, -0.0039840637",
            // 50.1234 x 1.0031666667 = 50.28212..., too low by 0.0179 of 50.30.
            "50.1234, 0.0031666667, 50.3000, 50.2821, 0.0035233045, -0.0179, -0.0003558648, -0.0035109344",
            // The estimate had the wrong direction, so "no change" was closer.
            "20, 0.01, 19.9, 20.2000, -0.0050000000, 0.3000, 0.0150753769, 0.0050251256",
            // Exactly right.
            "10, -0.02, 9.8, 9.8000, -0.0200000000, 0.0000, 0.0000000000, 0.0204081633"})
    void measuresTheErrorAgainstTheOfficialNav(String base, String movement, String official, String indicative,
            String officialChange, String error, String percentage, String noChange) {
        NavComparison comparison =
                NavComparison.of(new BigDecimal(base), new BigDecimal(movement), new BigDecimal(official));
        assertThat(comparison.indicativeNav()).isEqualTo(indicative);
        assertThat(comparison.officialChange()).isEqualTo(officialChange);
        assertThat(comparison.signedError()).isEqualByComparingTo(error);
        assertThat(comparison.percentageError()).isEqualTo(percentage);
        assertThat(comparison.noChangeError()).isEqualTo(noChange);
    }

    @Test
    void comparesTheEstimateWithTheNavOfTheSameDay() {
        AccuracyResult result = reconcile(estimate(AT_THE_END, "0.005"), nav(BEFORE, "100"), nav(DAY, "100.40"), ALL);
        assertThat(result.exclusion()).isNull();
        assertThat(result.comparison().signedError()).isEqualByComparingTo("0.10");
        assertThat(result.portfolioAgeDays()).isEqualTo(24);
        assertThat(result.providers()).containsExactly("PRICES", "PORTFOLIOS", "NAVS");
    }

    /** Continuous trading ends at 15:30, so 15:15 is the earliest time that counts. */
    @ParameterizedTest(name = "prices up to {0}: {1}")
    @CsvSource({
            "2026-12-24T09:59:00Z,",
            "2026-12-24T09:45:00Z,",
            "2026-12-24T09:44:59Z, ESTIMATE_NOT_NEAR_CLOSE",
            "2026-12-24T04:00:00Z, ESTIMATE_NOT_NEAR_CLOSE"})
    void needsPricesFromTheEndOfTheDay(String valuation, Exclusion expected) {
        assertThat(reconcile(estimate(valuation, "0.005"), nav(BEFORE, "100"), nav(DAY, "100.40"), ALL).exclusion())
                .isEqualTo(expected);
    }

    @Test
    void namesTheFirstReasonWhyADayDoesNotCount() {
        NavPoint base = nav(BEFORE, "100");
        NavPoint official = nav(DAY, "100.40");
        FinishedEstimate estimate = estimate(AT_THE_END, "0.005");
        assertThat(reconcile(null, null, null, ALL).exclusion()).isEqualTo(Exclusion.NO_ESTIMATE);
        assertThat(reconcile(estimate(AT_THE_END, null), null, null, ALL).exclusion())
                .isEqualTo(Exclusion.ESTIMATE_WITHHELD);
        assertThat(reconcile(estimate, null, official, ALL).exclusion()).isEqualTo(Exclusion.NO_BASE_NAV);
        assertThat(reconcile(estimate, base, null, ALL).exclusion()).isEqualTo(Exclusion.NO_OFFICIAL_NAV);
        for (String missing : ALL) {
            Set<String> others = ALL.stream().filter(code -> !code.equals(missing))
                    .collect(Collectors.toSet());
            assertThat(reconcile(estimate, base, official, others).exclusion())
                    .isEqualTo(Exclusion.SOURCE_NOT_PERMITTED);
        }
    }

    /** A large error never excludes a day. Only a jump of the official NAV itself does. */
    @Test
    void excludesAJumpOfTheOfficialNavButNoError() {
        AccuracyResult jump = reconcile(estimate(AT_THE_END, "0.001"), nav(BEFORE, "100"), nav(DAY, "10"), ALL);
        assertThat(jump.exclusion()).isEqualTo(Exclusion.LARGE_NAV_CHANGE);
        assertThat(jump.comparison()).isNull();
        assertThat(reconcile(estimate(AT_THE_END, "0.001"), nav(BEFORE, "100"), nav(DAY, "120"), ALL).exclusion())
                .isNull();
        assertThat(reconcile(estimate(AT_THE_END, "0.19"), nav(BEFORE, "100"), nav(DAY, "81"), ALL).exclusion())
                .isNull();
    }

    private static AccuracyResult reconcile(
            FinishedEstimate estimate, NavPoint base, NavPoint official, Set<String> permitted) {
        return Reconciler.reconcile(new Plan(1, 2, true), SESSION, EstimateBasis.LAST_INTRADAY, "EQ-1", estimate, BEFORE,
                base, official, permitted);
    }

    private static FinishedEstimate estimate(String valuation, String movement) {
        return new FinishedEstimate(2, Instant.parse(valuation), BEFORE, movement == null ? "LOW_COVERAGE" : null,
                movement == null ? null : new BigDecimal(movement), true, new BigDecimal("0.97"), "UPDATED",
                LocalDate.of(2026, 11, 30), 40, 1, "PRICES", "PORTFOLIOS");
    }

    private static NavPoint nav(LocalDate day, String value) {
        return new NavPoint(day, new BigDecimal(value), value,
                new DataProvider("NAVS", "Test", true, null, Set.of(), null, null));
    }
}
