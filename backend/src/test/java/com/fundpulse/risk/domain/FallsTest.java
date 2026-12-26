package com.fundpulse.risk.domain;

import static com.fundpulse.performance.domain.NavPoints.navs;
import static org.assertj.core.api.Assertions.assertThat;

import com.fundpulse.risk.api.FundRisk.Drawdown;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Worked out by hand. All NAVs are invented. */
class FallsTest {

    /** 100 to 90 is -10%, and 120 to 90 is -25%. The first fall is over before the second begins. */
    @Test
    void findsTheLargestFallAndItsRecovery() {
        Falls falls = Falls.of(navs("2026-01-01 100", "2026-01-02 90", "2026-01-05 120", "2026-01-06 102",
                "2026-01-07 90", "2026-01-08 108", "2026-01-09 120", "2026-01-12 125"));

        assertThat(falls.largest()).isEqualTo(drawdown("-25.0000", "2026-01-05", "2026-01-07", "2026-01-09"));
        assertThat(falls.points()).extracting(point -> point.percent().toPlainString()).containsExactly(
                "0.0000", "-10.0000", "0.0000", "-15.0000", "-25.0000", "-10.0000", "0.0000", "0.0000");
    }

    @Test
    void hasNoRecoveryWhileTheNavIsBelowThePeak() {
        assertThat(Falls.of(navs("2026-01-01 100", "2026-01-02 80", "2026-01-05 99.99")).largest())
                .isEqualTo(drawdown("-20.0000", "2026-01-01", "2026-01-02", null));
    }

    @Test
    void startsFromTheLastDayAtThePeakAndEndsOnTheFirstLow() {
        assertThat(Falls.of(navs("2026-01-01 100", "2026-01-02 100", "2026-01-05 90", "2026-01-06 90")).largest())
                .isEqualTo(drawdown("-10.0000", "2026-01-02", "2026-01-05", null));
    }

    @Test
    void isZeroWithoutDatesWhenTheNavNeverFell() {
        assertThat(Falls.of(navs("2026-01-01 100", "2026-01-02 100", "2026-01-05 101")).largest())
                .isEqualTo(new Drawdown(new BigDecimal("0.0000"), null, null, null));
    }

    private static Drawdown drawdown(String percent, String peak, String low, String recovered) {
        return new Drawdown(new BigDecimal(percent), LocalDate.parse(peak), LocalDate.parse(low),
                recovered == null ? null : LocalDate.parse(recovered));
    }
}
