package com.fundpulse.overlap.api;

import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedPortfolio;
import com.fundpulse.sourcing.api.DataProvider;
import java.util.List;

/** The only way to an overlap figure, so that every page shows the same one for the same two portfolios. */
public interface PortfolioOverlaps {

    /** Every pair once, in the order of the funds. */
    List<Pair> pairs(List<Fund> funds);

    /** @param portfolio null when there is none that may be used */
    record Fund(String schemeCode, long schemeId, DisclosedPortfolio portfolio) {
    }

    /**
     * @param sameFund    whether both are plans of one fund, with one portfolio
     * @param unavailable why there is no overlap of shares, or null
     * @param overlap     null when a fund has no portfolio
     */
    record Pair(String first, String second, boolean sameFund, OverlapUnavailable unavailable, PairOverlap overlap) {

        /** Sources that made a match possible, besides those of the portfolios. */
        public List<DataProvider> sources() {
            return overlap == null ? List.of() : overlap.stocks().stream()
                    .flatMap(stock -> stock.events().stream()).map(event -> event.source()).distinct().toList();
        }
    }

    enum OverlapUnavailable {
        /** At least one of the funds has no portfolio that may be used. */
        NO_PORTFOLIO,
        /** At least one of the portfolios has no Indian shares with an ISIN. */
        NO_SHARES
    }
}
