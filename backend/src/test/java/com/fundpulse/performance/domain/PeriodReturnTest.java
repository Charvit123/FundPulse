package com.fundpulse.performance.domain;

import static com.fundpulse.performance.domain.NavPoints.navs;
import static org.assertj.core.api.Assertions.assertThat;

import com.fundpulse.officialnav.api.NavPoint;
import com.fundpulse.performance.api.Unavailable;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PeriodReturnTest {

    private static final LocalDate END = LocalDate.of(2026, 12, 24);

    /** 24 December 2025 has a NAV, so it is the start. 22 / 20 = 1.1 */
    @Test
    void startsOnTheSameDayOfTheEarlierMonthOrYear() {
        PeriodReturn result = calculate(ReturnPeriod.ONE_YEAR, navs("2025-12-23 19", "2025-12-24 20", "2026-12-24 22"));

        assertThat(result.start().date()).isEqualTo("2025-12-24");
        assertThat(result.percent()).isEqualByComparingTo("10");
        assertThat(result.days()).isEqualTo(365);
        assertThat(result.annualised()).as("one year is not annualised").isNull();
        assertThat(result.unavailable()).isNull();
    }

    /** 24 December 2023 was a Sunday, so the period starts on Friday 22 December: 1098 days. 1.2 ^ (365 / 1098) */
    @Test
    void usesTheNavBeforeADayWithoutOneAndCountsTheRealDays() {
        PeriodReturn result = calculate(ReturnPeriod.THREE_YEARS,
                navs("2023-12-22 20", "2023-12-25 20.5", "2026-12-24 24"));

        assertThat(result.targetStart()).isEqualTo("2023-12-24");
        assertThat(result.start().date()).isEqualTo("2023-12-22");
        assertThat(result.days()).isEqualTo(1098);
        assertThat(result.percent()).isEqualByComparingTo("20");
        assertThat(result.annualised()).isEqualByComparingTo("6.2482");
    }

    @ParameterizedTest
    @CsvSource({
            "ONE_DAY, 2026-12-31, 2026-12-30", "ONE_WEEK, 2026-12-31, 2026-12-24",
            // A month without the day gives its last day.
            "ONE_MONTH, 2026-12-31, 2026-11-30", "THREE_MONTHS, 2026-05-31, 2026-02-28",
            "SIX_MONTHS, 2026-08-31, 2026-02-28", "ONE_YEAR, 2028-02-29, 2027-02-28",
            "FIVE_YEARS, 2026-12-31, 2021-12-31", "TEN_YEARS, 2026-02-28, 2016-02-28",
            "SINCE_FIRST_NAV, 2026-12-31, 2001-01-01"})
    void countsPeriodsInCalendarMonths(ReturnPeriod period, LocalDate end, LocalDate start) {
        assertThat(period.startFor(end, LocalDate.of(2001, 1, 1))).isEqualTo(start);
    }

    /** The start should be Wednesday 24 June 2026. */
    @ParameterizedTest
    @CsvSource({"2026-06-19, ", "2026-06-18, NO_NAV_NEAR_START"})
    void doesNotReachMoreThanFiveDaysBack(String lastNavBeforeTheStart, Unavailable reason) {
        PeriodReturn result = calculate(ReturnPeriod.SIX_MONTHS,
                navs(lastNavBeforeTheStart + " 10", "2026-06-25 10.1", "2026-12-24 11"));

        assertThat(result.unavailable()).isEqualTo(reason);
        assertThat(result.percent() == null).isEqualTo(reason != null);
    }

    @ParameterizedTest
    @CsvSource({"2025-12-24, ", "2025-12-25, NOT_ENOUGH_HISTORY"})
    void needsANavFromTheStartOfThePeriod(String firstNav, Unavailable reason) {
        assertThat(calculate(ReturnPeriod.ONE_YEAR, navs(firstNav + " 10", "2026-12-24 11")).unavailable())
                .isEqualTo(reason);
    }

    @ParameterizedTest
    @CsvSource({"2026-12-19, ", "2026-12-18, NO_NAV_NEAR_END"})
    void needsANavCloseToTheEnd(String lastNav, Unavailable reason) {
        PeriodReturn result = calculate(ReturnPeriod.ONE_MONTH, navs("2026-11-24 10", lastNav + " 11"));

        assertThat(result.unavailable()).isEqualTo(reason);
    }

    /** 12.1 / 10 = 1.21 over 730 days, which is 10% a year. */
    @ParameterizedTest
    @CsvSource({"2024-12-24, 12.1, 21.0000, 10.0000", "2025-12-24, 12.1, 21.0000, ", "2025-12-23, 10, 0.0000, 0.0000"})
    void annualisesSinceTheFirstNavOnlyAfterMoreThanOneYear(
            String first, String last, String percent, String annualised) {
        PeriodReturn result = calculate(ReturnPeriod.SINCE_FIRST_NAV, navs(first + " 10", "2026-12-24 " + last));

        assertThat(result.percent()).hasToString(percent);
        assertThat(result.annualised() == null ? null : result.annualised().toPlainString()).isEqualTo(annualised);
    }

    @Test
    void hasNoReturnFromASingleNav() {
        for (ReturnPeriod period : ReturnPeriod.values()) {
            assertThat(calculate(period, navs("2026-12-24 10")).unavailable()).isEqualTo(Unavailable.NOT_ENOUGH_HISTORY);
        }
    }

    /** The change into the start NAV is before the period. The change into the end NAV is part of it. */
    @ParameterizedTest
    @CsvSource({"2026-11-24, false", "2026-11-25, true", "2026-12-24, true", "2026-12-25, false"})
    void marksALargeNavChangeWithinThePeriod(LocalDate change, boolean marked) {
        List<NavPoint> navs = navs("2026-11-24 10", "2026-12-24 1000");
        PeriodReturn result = PeriodReturn.calculate(ReturnPeriod.ONE_MONTH, END, navs.getFirst().date(),
                day -> NavPoints.onOrBefore(navs, day), List.of(change));

        assertThat(result.largeChange()).isEqualTo(marked);
        assertThat(result.percent()).isEqualByComparingTo("9900");
    }

    private static PeriodReturn calculate(ReturnPeriod period, List<NavPoint> navs) {
        return PeriodReturn.calculate(
                period, END, navs.getFirst().date(), day -> NavPoints.onOrBefore(navs, day), List.of());
    }
}
