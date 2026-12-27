package com.fundpulse.holdings.api;

import com.fundpulse.sourcing.api.DataProvider;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads disclosed portfolios for calculations. */
public interface DisclosedPortfolios {

    /** A monthly portfolio should have been replaced after this. Assumption A-1 in PRODUCT_REQUIREMENTS.md. */
    int REPLACED_WITHIN_DAYS = 45;

    /**
     * The latest portfolio of each scheme that was held before a day, from sources whose data may be shown and used in
     * calculations. A scheme without one is absent.
     */
    Map<Long, DisclosedPortfolio> latestBefore(Collection<Long> schemeIds, LocalDate day);

    /** Only the days of those portfolios, without reading their holdings. */
    Map<Long, LatestPortfolio> latestDaysBefore(Collection<Long> schemeIds, LocalDate day);

    /**
     * The valid ISINs of Indian shares in every portfolio held since a day, by the day of the portfolio. From the same
     * sources as {@link #latestBefore}.
     */
    Map<LocalDate, Set<String>> sharesSince(LocalDate day);

    /** Why {@link #latestBefore} has no portfolio for a scheme. */
    Missing whyMissing(long amcId);

    enum Missing {
        /** FundPulse has no source for this fund house. */
        AMC_NOT_COVERED,
        /** There is a source, but its data may not be shown or used in calculations. */
        NOT_PERMITTED,
        /** The fund house is covered, but no portfolio of this fund was stored. */
        NOT_RECEIVED
    }

    /** @param asOf the day the portfolio was held */
    record DisclosedPortfolio(long id, LocalDate asOf, DataProvider source, List<DisclosedHolding> holdings) {
    }

    record LatestPortfolio(LocalDate asOf, DataProvider source) {
    }

    /** {@link HoldingRecord} explains the fields. Everything can be null, but a missing weight is never zero. */
    record DisclosedHolding(String name, String isin, AssetClass assetClass, String industry, BigDecimal weight) {
    }
}
