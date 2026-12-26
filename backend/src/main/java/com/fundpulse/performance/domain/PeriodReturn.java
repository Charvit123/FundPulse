package com.fundpulse.performance.domain;

import com.fundpulse.officialnav.api.NavPoint;
import com.fundpulse.performance.api.Unavailable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.function.Function;

/**
 * The return over one period, or the reason why there is none.
 *
 * @param targetStart  the day on which the period should start, or null when the plan has no NAV
 * @param start        the NAV used for that day, or null without a return
 * @param end          null without a return
 * @param percent      over the whole period, or null without a return
 * @param annualised   per year, or null for periods up to one year and without a return
 * @param largeChange  whether a NAV within the period was more than 20% away from the one before it
 * @param unavailable  null with a return
 */
public record PeriodReturn(
        ReturnPeriod period,
        LocalDate targetStart,
        NavPoint start,
        NavPoint end,
        BigDecimal percent,
        BigDecimal annualised,
        boolean largeChange,
        Unavailable unavailable) {

    /** A NAV can stand for a later day without one, such as a holiday, but not for longer than this. */
    static final int MAX_GAP_DAYS = 5;

    static PeriodReturn without(ReturnPeriod period, LocalDate targetStart, Unavailable reason) {
        return new PeriodReturn(period, targetStart, null, null, null, null, false, reason);
    }

    /**
     * @param firstNavDate the plan's first NAV date, or null when it has none
     * @param onOrBefore   the NAV of a day or else the latest one before it, or null
     * @param largeChanges days whose NAV was marked as a large change
     */
    static PeriodReturn calculate(ReturnPeriod period, LocalDate endDate, LocalDate firstNavDate,
            Function<LocalDate, NavPoint> onOrBefore, List<LocalDate> largeChanges) {
        if (firstNavDate == null) {
            return without(period, null, Unavailable.NO_NAV);
        }
        LocalDate target = period.startFor(endDate, firstNavDate);
        NavPoint end = onOrBefore.apply(endDate);
        if (end == null || isTooFar(end, endDate)) {
            return without(period, target, Unavailable.NO_NAV_NEAR_END);
        }
        if (firstNavDate.isAfter(target) || !target.isBefore(end.date())) {
            return without(period, target, Unavailable.NOT_ENOUGH_HISTORY);
        }
        NavPoint start = onOrBefore.apply(target);
        if (isTooFar(start, target)) {
            return without(period, target, Unavailable.NO_NAV_NEAR_START);
        }
        long days = ChronoUnit.DAYS.between(start.date(), end.date());
        return new PeriodReturn(period, target, start, end,
                ReturnMath.percent(ReturnMath.absolute(start.value(), end.value())),
                period.isAnnualised(endDate, firstNavDate)
                        ? ReturnMath.percent(ReturnMath.annualised(start.value(), end.value(), days)) : null,
                hasLargeChange(largeChanges, start.date(), end.date()),
                null);
    }

    static boolean hasLargeChange(List<LocalDate> largeChanges, LocalDate start, LocalDate end) {
        return largeChanges.stream().anyMatch(day -> day.isAfter(start) && !day.isAfter(end));
    }

    static boolean isTooFar(NavPoint nav, LocalDate day) {
        return nav.date().isBefore(day.minusDays(MAX_GAP_DAYS));
    }

    public long days() {
        return ChronoUnit.DAYS.between(start.date(), end.date());
    }
}
