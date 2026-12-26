package com.fundpulse.inav.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** The state of the newest estimates, for operators. It ignores rights and the release, so it must not be published. */
public interface EstimateMonitor {

    Snapshot snapshot();

    /**
     * @param problems           what needs attention. Empty when everything is in order
     * @param method             version in use
     * @param released           whether estimates from real data may be shown
     * @param approvedCategories fund categories that the method may be used for
     * @param valuationAt        newest price time with estimates, or null without any, like calculatedAt
     * @param shown              funds with a movement at that time
     * @param withheld           funds without one, by reason
     * @param lowestCoverage     smallest share of the equity with a usable price, as a fraction, over the funds with a
     *                           movement. Null without any, like medianCoverage
     */
    record Snapshot(List<Problem> problems, String method, boolean released, int approvedCategories,
            Instant valuationAt, Instant calculatedAt, long shown, Map<String, Long> withheld,
            BigDecimal lowestCoverage, BigDecimal medianCoverage) {
    }

    enum Problem {
        /** The market has been open for a while, funds are approved, and there is no estimate of the last 45 minutes. */
        ESTIMATES_LATE,
        /** At least one fund has no estimate at the newest time. */
        SOME_ESTIMATES_WITHHELD
    }
}
