package com.fundpulse.performance.domain;

import static com.fundpulse.performance.domain.NavPoints.navs;
import static org.assertj.core.api.Assertions.assertThat;

import com.fundpulse.performance.domain.RollingReturns.Point;
import com.fundpulse.performance.domain.RollingReturns.Window;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class RollingReturnsTest {

    /**
     * 11/10 = +10%, 9.6/12 = -20%, 15/12 = +25%, 12.6/12 = +5%. The start for 25 December 2026 is 25 December 2025,
     * which has no NAV, so the one of 24 December is used again.
     */
    @Test
    void calculatesOnePeriodForEachNavWithAFullYearBeforeIt() {
        RollingReturns result = RollingReturns.calculate(navs(
                "2025-12-23 10", "2025-12-24 12", "2025-12-29 12",
                "2026-12-23 11", "2026-12-24 9.6", "2026-12-25 15", "2026-12-29 12.6"), Window.ONE_YEAR);

        assertThat(result.points()).extracting(Point::start).extracting(LocalDate::toString)
                .containsExactly("2025-12-23", "2025-12-24", "2025-12-24", "2025-12-29");
        assertThat(result.points()).extracting(point -> point.percent().toPlainString())
                .containsExactly("10.0000", "-20.0000", "25.0000", "5.0000");
        assertThat(result.minimum()).isEqualByComparingTo("-20");
        assertThat(result.median()).isEqualByComparingTo("7.5");
        assertThat(result.maximum()).isEqualByComparingTo("25");
        assertThat(result.skipped()).isZero();
    }

    /** 1.331 over 1096 days, because 2024 was a leap year. */
    @Test
    void annualisesLongerWindows() {
        RollingReturns result = RollingReturns.calculate(navs("2023-12-24 10", "2026-12-24 13.31"), Window.THREE_YEARS);

        assertThat(result.points()).containsExactly(new Point(
                LocalDate.of(2023, 12, 24), LocalDate.of(2026, 12, 24), new BigDecimal("9.9904")));
        assertThat(result.median()).isEqualByComparingTo("9.9904");
    }

    /** The second period should start on 1 July 2025, but the NAV before that is from January. */
    @Test
    void skipsPeriodsWithoutANavNearTheirStart() {
        RollingReturns result = RollingReturns.calculate(
                navs("2025-01-10 10", "2026-01-12 11", "2026-07-01 12"), Window.ONE_YEAR);

        assertThat(result.points()).extracting(Point::end).containsExactly(LocalDate.of(2026, 1, 12));
        assertThat(result.skipped()).isEqualTo(1);
    }

    @Test
    void isEmptyWithoutAFullPeriod() {
        for (var navs : List.of(navs("2026-12-24 10"), navs("2025-12-25 10", "2026-12-24 11"))) {
            RollingReturns result = RollingReturns.calculate(navs, Window.ONE_YEAR);
            assertThat(result.points()).isEmpty();
            assertThat(result.median()).isNull();
            assertThat(result.skipped()).isZero();
        }
    }
}
