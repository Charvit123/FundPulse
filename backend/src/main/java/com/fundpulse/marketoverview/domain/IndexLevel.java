package com.fundpulse.marketoverview.domain;

import com.fundpulse.marketdata.api.ReferenceSeries.TotalReturnLevels;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * The latest official closing level of a benchmark's total return index. Never a level from during the day.
 *
 * @param previousDay the last level before it, or null when there is none within 7 days
 * @param change      since then, in percent, or null
 */
public record IndexLevel(String name, LocalDate day, BigDecimal level, LocalDate previousDay, BigDecimal change) {

    /** Bridges a weekend with holidays. A longer gap means that levels are missing. */
    private static final int LONGEST_GAP_DAYS = 7;

    /** @param levels with at least one day */
    static IndexLevel of(String name, TotalReturnLevels levels) {
        NavigableMap<LocalDate, BigDecimal> byDay = new TreeMap<>(levels.byDay());
        LocalDate day = byDay.lastKey();
        BigDecimal level = byDay.get(day);
        LocalDate before = byDay.lowerKey(day);
        if (before == null || before.isBefore(day.minusDays(LONGEST_GAP_DAYS))) {
            return new IndexLevel(name, day, level, null, null);
        }
        return new IndexLevel(name, day, level, before, level.divide(byDay.get(before), MathContext.DECIMAL128)
                .subtract(BigDecimal.ONE).movePointRight(2).setScale(4, RoundingMode.HALF_EVEN));
    }
}
