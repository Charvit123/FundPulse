package com.fundpulse.inav.api;

import com.fundpulse.marketdata.api.FreshnessStatus;
import com.fundpulse.sourcing.api.DataProvider;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The estimates of many funds at one moment, as section 11 of EQ-1 in docs/FINANCIAL_CALCULATIONS.md defines them. They
 * are never official NAVs. Movements, weights and coverage are fractions, not percentages.
 */
public interface MarketEstimates {

    /** Codes of the categories that a reviewer has approved for the method. */
    Set<String> supportedCategories();

    /** Whether estimates from real data are shown although their accuracy has not been checked. */
    boolean areUnverified();

    /** The newest finished estimates of the given funds, whose categories must be supported. */
    MarketDay latest(Collection<Long> schemeIds);

    /** How the estimates of single funds went during a day, up to a time. Withheld ones are left out. */
    Map<Long, Map<Instant, BigDecimal>> courses(Collection<Long> schemeIds, LocalDate day, Instant until);

    /** Why there are no estimates at all. */
    enum Unavailable {
        /** No fund of an approved category is known. */
        NO_SUPPORTED_FUNDS,
        NOT_CALCULATED,
        NOT_PERMITTED,
        /** The method has not passed its accuracy check yet. */
        NOT_RELEASED
    }

    /**
     * @param unavailable null when at least one estimate may be shown, also when all of those are withheld. Otherwise
     *                    everything else is null or empty
     * @param method      version of the method
     */
    record MarketDay(Unavailable unavailable, String method, Basis basis, List<FundMovement> funds,
            Map<String, Integer> missing, BigDecimal median, List<MedianPoint> medians, SectorDay sectors,
            List<DataProvider> sources) {
    }

    /**
     * What all the estimates share.
     *
     * @param valuationAt  the newest price time of the source
     * @param calculatedAt when the last of them was calculated
     * @param sessionEnded whether these are the last estimates of the session
     */
    record Basis(LocalDate tradeDate, Instant valuationAt, Instant calculatedAt, FreshnessStatus freshness,
            boolean sessionEnded, long priceDelayMinutes) {
    }

    /**
     * A fund with an estimate.
     *
     * @param complete      whether nearly all of its equity has a usable price
     * @param portfolioDate the day the holdings are from
     */
    record FundMovement(long schemeId, BigDecimal movement, BigDecimal coverage, boolean complete,
            LocalDate portfolioDate) {
    }

    /** @param funds how many funds had an estimate at that time */
    record MedianPoint(Instant valuationAt, BigDecimal movement, int funds) {
    }

    /**
     * @param funds             funds that are included
     * @param fundsLeftOut      funds with an estimate, but with a sector for less than 95% of their shares
     * @param sectors           the largest average weight first
     */
    record SectorDay(int funds, int fundsLeftOut, List<SectorMovement> sectors) {
    }

    /**
     * @param name          in the fund houses' words
     * @param funds         how many funds hold shares of it
     * @param averageWeight over all included funds, each counting the same
     * @param movement      average change of its shares, weighted by their weight in the funds. Null when less than 85%
     *                      of its weight has a usable price
     */
    record SectorMovement(String name, int funds, BigDecimal averageWeight, BigDecimal movement) {
    }
}
