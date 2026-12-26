package com.fundpulse.performance.domain;

import com.fundpulse.officialnav.api.NavPoint;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The return of every period of the same length, one ending on each day with a NAV.
 *
 * @param points  oldest first
 * @param skipped periods left out because no NAV is near enough to their start
 * @param minimum null, like the median and maximum, when there are no points
 */
public record RollingReturns(
        List<Point> points, int skipped, BigDecimal minimum, BigDecimal median, BigDecimal maximum) {

    public enum Window {
        ONE_YEAR("1Y", 1), THREE_YEARS("3Y", 3), FIVE_YEARS("5Y", 5);

        private final String code;
        private final int years;

        Window(String code, int years) {
            this.code = code;
            this.years = years;
        }

        public String code() {
            return code;
        }

        /** Returns over more than one year are per year. */
        public boolean isAnnualised() {
            return years > 1;
        }
    }

    public record Point(LocalDate start, LocalDate end, BigDecimal percent) {
    }

    /** @param navs oldest first, one for each day */
    static RollingReturns calculate(List<NavPoint> navs, Window window) {
        Period length = Period.ofYears(window.years);
        List<Point> points = new ArrayList<>();
        List<BigDecimal> returns = new ArrayList<>();
        int skipped = 0;
        // Later end dates never have earlier start dates, so the start only moves forward.
        int start = 0;
        for (NavPoint end : navs) {
            LocalDate target = end.date().minus(length);
            if (navs.getFirst().date().isAfter(target)) {
                continue;
            }
            while (!navs.get(start + 1).date().isAfter(target)) {
                start++;
            }
            NavPoint from = navs.get(start);
            if (PeriodReturn.isTooFar(from, target)) {
                skipped++;
                continue;
            }
            BigDecimal value = window.isAnnualised()
                    ? ReturnMath.annualised(from.value(), end.value(), ChronoUnit.DAYS.between(from.date(), end.date()))
                    : ReturnMath.absolute(from.value(), end.value());
            returns.add(value);
            points.add(new Point(from.date(), end.date(), ReturnMath.percent(value)));
        }
        if (points.isEmpty()) {
            return new RollingReturns(points, skipped, null, null, null);
        }
        Collections.sort(returns);
        return new RollingReturns(points, skipped, ReturnMath.percent(returns.getFirst()),
                ReturnMath.percent(ReturnMath.median(returns)), ReturnMath.percent(returns.getLast()));
    }
}
