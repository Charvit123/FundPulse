package com.fundpulse.reconciliation.domain;

import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.inav.api.FinishedEstimates.FinishedEstimate;
import com.fundpulse.officialnav.api.NavPoint;
import com.fundpulse.reconciliation.domain.AccuracyResult.Nav;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Set;

/**
 * Pairs one estimate with one official NAV, as method ACC-1 in docs/FINANCIAL_CALCULATIONS.md defines it. It uses no
 * clock and no database, and never looks at the error when it decides whether a day counts.
 */
final class Reconciler {

    /** The last estimate must have prices from at least this close to the end of continuous trading. */
    static final Duration NEAR_CLOSE = Duration.ofMinutes(15);
    private static final BigDecimal LARGE_CHANGE = new BigDecimal("0.20");

    private Reconciler() {
    }

    /**
     * @param estimate  the last one of the session, or null when there is none
     * @param baseDate  the trading day before
     * @param base      official NAV of exactly that day, or null
     * @param official  official NAV of exactly the session's day, or null
     * @param permitted codes of the sources whose data may be used in calculations
     */
    static AccuracyResult reconcile(Plan plan, TradingSession session, EstimateBasis basis, String method,
            FinishedEstimate estimate, LocalDate baseDate, NavPoint base, NavPoint official, Set<String> permitted) {
        Exclusion exclusion = exclusion(session, estimate, base, official, permitted);
        NavComparison comparison = null;
        if (exclusion == null) {
            comparison = NavComparison.of(base.value(), estimate.movement(), official.value());
            if (comparison.officialChange().abs().compareTo(LARGE_CHANGE) > 0) {
                exclusion = Exclusion.LARGE_NAV_CHANGE;
                comparison = null;
            }
        }
        return new AccuracyResult(plan.id(), session.date(), basis, method, plan.representsFund(), exclusion, estimate,
                baseDate, Nav.of(base), Nav.of(official), comparison);
    }

    private static Exclusion exclusion(TradingSession session, FinishedEstimate estimate, NavPoint base,
            NavPoint official, Set<String> permitted) {
        if (estimate == null) {
            return Exclusion.NO_ESTIMATE;
        }
        if (estimate.valuationTime().isBefore(session.closesAt().minus(NEAR_CLOSE))) {
            return Exclusion.ESTIMATE_NOT_NEAR_CLOSE;
        }
        if (estimate.movement() == null) {
            return Exclusion.ESTIMATE_WITHHELD;
        }
        if (!permitted.containsAll(estimate.providers())
                || base != null && !permitted.contains(base.source().code())
                || official != null && !permitted.contains(official.source().code())) {
            return Exclusion.SOURCE_NOT_PERMITTED;
        }
        if (base == null) {
            return Exclusion.NO_BASE_NAV;
        }
        return official == null ? Exclusion.NO_OFFICIAL_NAV : null;
    }

    /** @param representsFund whether it stands for its fund in figures over several funds */
    record Plan(long id, long schemeId, boolean representsFund) {
    }
}
