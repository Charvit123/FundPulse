package com.fundpulse.performance.domain;

import com.fundpulse.officialnav.api.NavPoint;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.UsageRight;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/** Invented NAVs for tests. */
public final class NavPoints {

    private static final DataProvider SOURCE = new DataProvider(
            "TEST", "Test", true, null, Set.of(UsageRight.DISPLAY, UsageRight.DERIVE), null, null);

    private NavPoints() {
    }

    public static NavPoint nav(String date, String value) {
        return new NavPoint(LocalDate.parse(date), new BigDecimal(value), value, SOURCE);
    }

    /** From texts such as "2026-12-24 31.40", oldest first. */
    public static List<NavPoint> navs(String... rows) {
        return Arrays.stream(rows).map(row -> row.split(" ")).map(row -> nav(row[0], row[1])).toList();
    }

    static NavPoint onOrBefore(List<NavPoint> navs, LocalDate day) {
        return navs.stream().filter(nav -> !nav.date().isAfter(day)).reduce((earlier, later) -> later).orElse(null);
    }
}
