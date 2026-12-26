package com.fundpulse.holdings.api;

import com.fundpulse.sourcing.api.DataProvider;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Reads disclosed portfolios for calculations. */
public interface DisclosedPortfolios {

    /**
     * The latest portfolio of each scheme that was held before a day, from sources whose data may be shown and used in
     * calculations. A scheme without one is absent.
     */
    Map<Long, DisclosedPortfolio> latestBefore(Collection<Long> schemeIds, LocalDate day);

    /** @param asOf the day the portfolio was held */
    record DisclosedPortfolio(long id, LocalDate asOf, DataProvider source, List<DisclosedHolding> holdings) {
    }

    /** {@link HoldingRecord} explains the fields. Everything can be null, but a missing weight is never zero. */
    record DisclosedHolding(String name, String isin, AssetClass assetClass, BigDecimal weight) {
    }
}
