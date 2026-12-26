package com.fundpulse.inav.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;
import java.util.Set;

/**
 * Stored estimates of finished days, for comparing them with official NAVs. They come without any check of rights or of
 * the release, which is up to the caller. Movements and coverage are fractions, not percentages.
 */
public interface FinishedEstimates {

    /** The version of the method that is used now. */
    String currentMethod();

    /** Whether results from real data may be shown for a version. The version must exist. */
    boolean isReleased(String method);

    /** The first day with a record of each fund, also a withheld one. A fund that never had one is absent. */
    Map<Long, LocalDate> firstDays(Collection<Long> schemeIds, String method);

    /** The very last estimate that was stored for each fund on a day, also when it was withheld. */
    Map<Long, FinishedEstimate> lastIntraday(Collection<Long> schemeIds, String method, LocalDate day);

    /** The estimate of each fund from the official closing prices of a day. */
    Map<Long, FinishedEstimate> fromOfficialCloses(Collection<Long> schemeIds, String method, LocalDate day);

    /**
     * @param valuationTime      the newest price time that is in it
     * @param withheldReason     code, or null when there is a movement
     * @param movement           since the previous close, or null when withheld
     * @param complete           whether nearly all of the equity had a usable price
     * @param coverage           null when it was withheld before prices were looked at. The same applies to weightBasis
     * @param weightBasis        whether the disclosed weights were moved to the previous close
     * @param disclosedOn        day of the portfolio, or null without one. The same applies to its provider
     */
    record FinishedEstimate(long schemeId, Instant valuationTime, LocalDate baseNavDate, String withheldReason,
            BigDecimal movement, boolean complete, BigDecimal coverage, String weightBasis, LocalDate disclosedOn,
            int pricedHoldings, int unpricedHoldings, String priceProvider, String disclosureProvider) {

        public Set<String> providers() {
            return disclosureProvider == null ? Set.of(priceProvider) : Set.of(priceProvider, disclosureProvider);
        }
    }
}
