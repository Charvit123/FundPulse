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

class GrowthOf100Test {

    private static final List<NavPoint> NAVS =
            navs("2026-12-01 30", "2026-12-04 32", "2026-12-07 40", "2026-12-08 28", "2026-12-24 48");

    /** 5 December has no NAV, so the one of 4 December is the start: 40 / 32 = 1.25 and 28 / 32 = 0.875. */
    @Test
    void startsAt100OnTheLastNavBeforeTheCommonStart() {
        GrowthOf100 growth = GrowthOf100.calculate(NAVS, day("2026-12-05"), day("2026-12-10"));

        assertThat(growth.unavailable()).isNull();
        assertThat(growth.points()).extracting(point -> point.day() + " " + point.value())
                .containsExactly("2026-12-04 100.0000", "2026-12-07 125.0000", "2026-12-08 87.5000");
    }

    @Test
    void roundsOnlyTheResult() {
        // 10 / 3 * 100 = 333.33333...
        assertThat(GrowthOf100.calculate(navs("2026-12-01 3", "2026-12-02 10"), day("2026-12-01"), day("2026-12-02"))
                .points().getLast().value()).hasToString("333.3333");
    }

    @ParameterizedTest
    @CsvSource({"2026-11-30, 2026-12-08, NOT_ENOUGH_HISTORY", "2026-12-08, 2026-12-08, NOT_ENOUGH_HISTORY",
            "2026-12-14, 2026-12-24, NO_NAV_NEAR_START", "2026-12-01, 2026-12-14, NO_NAV_NEAR_END",
            "2026-11-01, 2026-11-30, NO_NAV_NEAR_END"})
    void saysWhyThereIsNoLine(String start, String end, Unavailable reason) {
        GrowthOf100 growth = GrowthOf100.calculate(NAVS, day(start), day(end));
        assertThat(growth.unavailable()).isEqualTo(reason);
        assertThat(growth.points()).isEmpty();
    }

    private static LocalDate day(String text) {
        return LocalDate.parse(text);
    }
}
