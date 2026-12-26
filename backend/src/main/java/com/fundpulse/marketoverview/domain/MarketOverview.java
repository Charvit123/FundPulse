package com.fundpulse.marketoverview.domain;

import com.fundpulse.fund.api.FundCatalog.PlanDescription;
import com.fundpulse.inav.api.MarketEstimates.FundMovement;
import com.fundpulse.inav.api.MarketEstimates.MarketDay;
import com.fundpulse.marketdata.api.PriceFeed.FeedStatus;
import com.fundpulse.performance.api.Unavailable;
import com.fundpulse.sourcing.api.DataProvider;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Everything the dashboard shows, read at one moment. Official returns and estimates are separate parts, each with its
 * own sources, and never mixed in one figure.
 */
public record MarketOverview(Instant createdAt, MarketSession session, Estimates estimates, Categories categories,
        Indices indices, FeedStatus prices, NavAge navs, PortfolioAge portfolios, List<Notice> notices) {

    /**
     * @param movers funds with an estimate, from the largest rise to the largest fall
     * @param totalFunds funds of the approved categories, with or without an estimate
     */
    public record Estimates(MarketDay day, Breadth breadth, int totalFunds, List<Mover> movers) {
    }

    /** @param plan the one that the fund's page opens with. All its plans have the same movement */
    public record Mover(PlanDescription plan, FundMovement estimate) {
    }

    /**
     * @param unavailable why there are no returns, or null
     * @param endDate     the last day of every return, or null
     */
    public record Categories(Unavailable unavailable, LocalDate endDate, List<CategoryReturns> categories,
            List<DataProvider> sources) {
    }

    /** @param levels empty as long as no source of index levels is approved */
    public record Indices(List<IndexLevel> levels, List<DataProvider> sources) {
    }

    /**
     * The latest official NAVs, one plan for each fund.
     *
     * @param newest   the newest NAV date of any fund, or null without any NAV
     * @param expected the trading day whose NAVs should have arrived, or null when it is not known
     * @param upToDate funds that have reached it
     * @param late     funds whose latest NAV is older
     * @param missing  funds without a NAV
     */
    public record NavAge(LocalDate newest, LocalDate expected, int upToDate, int late, int missing) {
    }

    /**
     * The latest disclosed portfolio of each fund.
     *
     * @param overdue funds whose portfolio should have been replaced by a newer one
     * @param missing funds without a portfolio
     */
    public record PortfolioAge(LocalDate newest, LocalDate oldest, int disclosed, int overdue, int missing) {
    }

    /** @param funds how many are affected, or null when the notice is not about single funds */
    public record Notice(Kind kind, Integer funds) {

        /** Problems that a reader should know about, in the order of their weight. */
        public enum Kind {
            PRICES_UNAVAILABLE,
            PRICES_STALE,
            ESTIMATES_STALE,
            ESTIMATES_NOT_RELEASED,
            FUNDS_WITHOUT_ESTIMATE,
            NAVS_LATE,
            PORTFOLIOS_OVERDUE,
            HOLIDAYS_UNKNOWN
        }
    }
}
