package com.fundpulse.performance.domain;

import com.fundpulse.officialnav.api.NavPoint;
import com.fundpulse.performance.api.FundReturns.GrowthPoint;
import com.fundpulse.performance.api.Unavailable;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/**
 * NAVs scaled so that the first one is 100.
 *
 * @param points      oldest first, one for each published NAV. Empty when there are none
 * @param unavailable null when there are points
 */
public record GrowthOf100(List<GrowthPoint> points, Unavailable unavailable) {

    private static final BigDecimal HUNDRED = new BigDecimal(100);

    static GrowthOf100 without(Unavailable reason) {
        return new GrowthOf100(List.of(), reason);
    }

    /** Uses the same rule for missing days as a return over the same period. */
    static GrowthOf100 calculate(List<NavPoint> navs, LocalDate targetStart, LocalDate targetEnd) {
        List<NavPoint> upToEnd = navs.stream().filter(nav -> !nav.date().isAfter(targetEnd)).toList();
        if (upToEnd.isEmpty() || PeriodReturn.isTooFar(upToEnd.getLast(), targetEnd)) {
            return without(Unavailable.NO_NAV_NEAR_END);
        }
        NavPoint start = upToEnd.stream().filter(nav -> !nav.date().isAfter(targetStart))
                .reduce((earlier, later) -> later).orElse(null);
        if (start == null || !targetStart.isBefore(upToEnd.getLast().date())) {
            return without(Unavailable.NOT_ENOUGH_HISTORY);
        }
        if (PeriodReturn.isTooFar(start, targetStart)) {
            return without(Unavailable.NO_NAV_NEAR_START);
        }
        return new GrowthOf100(upToEnd.stream().filter(nav -> !nav.date().isBefore(start.date()))
                .map(nav -> new GrowthPoint(nav.date(), nav.value().multiply(HUNDRED)
                        .divide(start.value(), MathContext.DECIMAL64).setScale(4, RoundingMode.HALF_EVEN)))
                .toList(), null);
    }
}
