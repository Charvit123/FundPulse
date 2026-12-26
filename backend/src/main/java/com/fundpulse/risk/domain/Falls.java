package com.fundpulse.risk.domain;

import com.fundpulse.officialnav.api.NavPoint;
import com.fundpulse.risk.api.FundRisk.Drawdown;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * How far the NAV was below its highest value so far, on each day with a NAV.
 *
 * @param points  oldest first, one for each NAV
 * @param largest the largest of these falls
 */
public record Falls(List<Point> points, Drawdown largest) {

    /** @param percent zero or below, with 4 decimals */
    public record Point(LocalDate day, BigDecimal percent) {
    }

    /** @param navs of one period, oldest first and not empty. A peak before the period does not count */
    static Falls of(List<NavPoint> navs) {
        List<Point> points = new ArrayList<>();
        NavPoint peak = navs.getFirst();
        NavPoint peakBeforeLow = null;
        NavPoint low = null;
        BigDecimal largest = BigDecimal.ZERO;
        for (NavPoint nav : navs) {
            if (nav.value().compareTo(peak.value()) >= 0) {
                peak = nav;
            }
            BigDecimal fall = RiskMath.change(peak.value(), nav.value());
            if (fall.compareTo(largest) < 0) {
                largest = fall;
                peakBeforeLow = peak;
                low = nav;
            }
            points.add(new Point(nav.date(), percent(fall)));
        }
        return new Falls(points, low == null ? new Drawdown(percent(BigDecimal.ZERO), null, null, null)
                : new Drawdown(percent(largest), peakBeforeLow.date(), low.date(),
                        recovery(navs, peakBeforeLow, low)));
    }

    private static LocalDate recovery(List<NavPoint> navs, NavPoint peak, NavPoint low) {
        return navs.stream()
                .filter(nav -> nav.date().isAfter(low.date()) && nav.value().compareTo(peak.value()) >= 0)
                .map(NavPoint::date).findFirst().orElse(null);
    }

    private static BigDecimal percent(BigDecimal fraction) {
        return fraction.movePointRight(2).setScale(4, RoundingMode.HALF_EVEN);
    }
}
