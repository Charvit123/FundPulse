package com.fundpulse.inav.domain;

import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.fund.api.SchemeProfile;
import com.fundpulse.holdings.api.AssetClass;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedHolding;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedPortfolio;
import com.fundpulse.inav.domain.Estimate.EstimatedHolding;
import com.fundpulse.inav.domain.Estimate.Status;
import com.fundpulse.inav.domain.Estimate.WeightBasis;
import com.fundpulse.marketdata.api.EstimatePrices.Action;
import com.fundpulse.marketdata.api.EstimatePrices.Quote;
import com.fundpulse.marketdata.api.EstimatePrices.Snapshot;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Method EQ-1 for domestic equity funds, as docs/FINANCIAL_CALCULATIONS.md defines it. A change that alters a figure
 * needs a new version. It uses no clock and no database, so the same input always gives the same result.
 */
public final class EquityMethod {

    public static final String VERSION = "EQ-1";

    /** Assumption A-1 in PRODUCT_REQUIREMENTS.md. */
    static final int MAXIMUM_PORTFOLIO_AGE_DAYS = 45;
    /** Assumption A-4. */
    private static final BigDecimal COMPLETE_COVERAGE = new BigDecimal("0.95");
    private static final BigDecimal MINIMUM_COVERAGE = new BigDecimal("0.85");
    /** The widest daily price band of the exchanges. */
    private static final BigDecimal LARGE_MOVE = new BigDecimal("0.20");

    private static final Set<AssetClass> CASH_LIKE = Set.of(AssetClass.CASH, AssetClass.MONEY_MARKET);
    private static final MathContext PRECISION = MathContext.DECIMAL128;
    private static final int STORED_DECIMALS = 10;

    private EquityMethod() {
    }

    /**
     * @param portfolio the latest one from before the session's day, or null when there is none
     * @param prices    read for the ISINs and the day of the portfolio
     * @param session   the session that the prices belong to
     */
    static Estimate calculate(
            SchemeProfile scheme, DisclosedPortfolio portfolio, Snapshot prices, TradingSession session) {
        WithheldReason unsuitable = unsuitable(scheme, portfolio, session.date());
        if (unsuitable != null) {
            return Estimate.withheld(unsuitable, portfolio == null ? null : portfolio.id());
        }
        Map<String, BigDecimal> closes = prices.closes().get(portfolio.asOf());
        LocalDate comparedFrom = closes == null ? session.date() : portfolio.asOf().plusDays(1);
        if (!prices.corporateActions().areKnown(comparedFrom, session.date())) {
            return Estimate.withheld(WithheldReason.CORPORATE_ACTIONS_UNKNOWN, portfolio.id());
        }
        List<Share> shares = portfolio.holdings().stream()
                .filter(EquityMethod::isShareHeld)
                .map(holding -> Share.of(holding, prices, closes, session, comparedFrom))
                .toList();
        return combine(portfolio, shares, closes == null ? WeightBasis.DISCLOSED : WeightBasis.UPDATED);
    }

    private static WithheldReason unsuitable(SchemeProfile scheme, DisclosedPortfolio portfolio, LocalDate day) {
        if (!scheme.openEnded()) {
            return WithheldReason.NOT_OPEN_ENDED;
        }
        if (scheme.ended()) {
            return WithheldReason.FUND_ENDED;
        }
        if (portfolio == null) {
            return WithheldReason.NO_PORTFOLIO;
        }
        if (ChronoUnit.DAYS.between(portfolio.asOf(), day) > MAXIMUM_PORTFOLIO_AGE_DAYS) {
            return WithheldReason.PORTFOLIO_TOO_OLD;
        }
        return Exposure.of(portfolio.holdings()).problem();
    }

    /** Also a share without a weight, so that it is reported. Exposure counts short positions as derivatives. */
    private static boolean isShareHeld(DisclosedHolding holding) {
        return holding.assetClass() == AssetClass.EQUITY && (holding.weight() == null || holding.weight().signum() > 0);
    }

    private static Estimate combine(DisclosedPortfolio portfolio, List<Share> shares, WeightBasis basis) {
        // Step 2: move each weight to the previous close. An unusable share is assumed to have grown like the others.
        BigDecimal pricedDisclosed = BigDecimal.ZERO;
        BigDecimal pricedGrown = BigDecimal.ZERO;
        for (Share share : shares) {
            if (share.problem == null) {
                pricedDisclosed = pricedDisclosed.add(share.disclosedWeight());
                pricedGrown = pricedGrown.add(share.grownWeight(null));
            }
        }
        BigDecimal averageGrowth = pricedDisclosed.signum() == 0
                ? BigDecimal.ONE : pricedGrown.divide(pricedDisclosed, PRECISION);
        BigDecimal equity = BigDecimal.ZERO;
        for (Share share : shares) {
            if (share.disclosedWeight() != null) {
                equity = equity.add(share.grownWeight(averageGrowth));
            }
        }
        BigDecimal cash = BigDecimal.ZERO;
        BigDecimal other = BigDecimal.ZERO;
        for (DisclosedHolding holding : portfolio.holdings()) {
            if (holding.weight() == null || isShareHeld(holding)) {
                continue;
            }
            if (CASH_LIKE.contains(orOther(holding.assetClass()))) {
                cash = cash.add(holding.weight());
            } else {
                other = other.add(holding.weight());
            }
        }
        BigDecimal total = equity.add(cash).add(other);

        // Step 3: each share's return times its weight.
        List<EstimatedHolding> holdings = new ArrayList<>();
        BigDecimal pricedMovement = BigDecimal.ZERO;
        Instant oldest = null;
        Instant newest = null;
        for (Share share : shares) {
            BigDecimal weight = share.disclosedWeight() == null
                    ? null : share.grownWeight(averageGrowth).divide(total, PRECISION);
            BigDecimal contribution = null;
            if (share.problem == null) {
                contribution = weight.multiply(share.stockReturn, PRECISION);
                pricedMovement = pricedMovement.add(contribution);
                Instant at = share.quote.priceAt();
                oldest = oldest == null || at.isBefore(oldest) ? at : oldest;
                newest = newest == null || at.isAfter(newest) ? at : newest;
            }
            holdings.add(share.result(weight, contribution));
        }

        // Steps 4 to 7: the unpriced shares move like the average of the priced ones, everything else not at all.
        BigDecimal coverage = equity.signum() == 0 ? BigDecimal.ZERO : pricedGrown.divide(equity, PRECISION);
        boolean withheld = coverage.compareTo(MINIMUM_COVERAGE) < 0;
        Status status = withheld ? Status.WITHHELD
                : coverage.compareTo(COMPLETE_COVERAGE) < 0 ? Status.PARTIAL : Status.COMPLETE;
        return new Estimate(status, withheld ? WithheldReason.LOW_COVERAGE : null, portfolio.id(),
                withheld ? null : stored(pricedMovement.divide(coverage, PRECISION)),
                withheld ? null : stored(pricedMovement),
                // Never rounded up, so that it does not seem to reach a limit that it missed.
                coverage.setScale(STORED_DECIMALS, RoundingMode.DOWN),
                stored(equity.divide(total, PRECISION)), stored(cash.divide(total, PRECISION)),
                stored(other.divide(total, PRECISION)), basis, oldest, newest, holdings);
    }

    private static AssetClass orOther(AssetClass assetClass) {
        return assetClass == null ? AssetClass.OTHER : assetClass;
    }

    private static BigDecimal stored(BigDecimal value) {
        return value == null ? null : value.setScale(STORED_DECIMALS, RoundingMode.HALF_EVEN);
    }

    /**
     * One disclosed share with what is known about its price.
     *
     * @param growth      price at the previous close divided by the one of the disclosure day, or null with a problem
     * @param stockReturn since the previous close, or null when it cannot be calculated
     */
    private record Share(DisclosedHolding holding, Quote quote, BigDecimal growth, BigDecimal stockReturn,
            HoldingProblem problem) {

        /** @param closes of the disclosure day by ISIN, or null when none are stored */
        static Share of(DisclosedHolding holding, Snapshot prices, Map<String, BigDecimal> closes,
                TradingSession session, LocalDate comparedFrom) {
            String isin = holding.isin();
            Quote quote = isin == null ? null : prices.quotes().get(isin);
            BigDecimal stockReturn = quote == null || quote.price() == null || quote.previousClose() == null ? null
                    : quote.price().subtract(quote.previousClose()).divide(quote.previousClose(), PRECISION);
            HoldingProblem problem;
            if (holding.weight() == null) {
                problem = HoldingProblem.NO_WEIGHT;
            } else if (isin == null) {
                problem = HoldingProblem.NO_ISIN;
            } else if (prices.ambiguous().contains(isin)) {
                problem = HoldingProblem.AMBIGUOUS_ISIN;
            } else if (quote == null) {
                problem = HoldingProblem.NOT_LISTED;
            } else if (isDisturbed(prices.corporateActions().of(isin), comparedFrom, session.date())) {
                problem = HoldingProblem.CORPORATE_ACTION;
            } else if (quote.price() == null) {
                problem = HoldingProblem.NO_PRICE;
            } else if (quote.stale() || quote.priceAt().isBefore(session.opensAt())
                    || quote.priceAt().isAfter(session.endsAt())) {
                problem = HoldingProblem.STALE_PRICE;
            } else if (quote.previousClose() == null) {
                problem = HoldingProblem.NO_PREVIOUS_CLOSE;
            } else if (closes != null && closes.get(isin) == null) {
                problem = HoldingProblem.NO_DISCLOSURE_CLOSE;
            } else if (stockReturn.abs().compareTo(LARGE_MOVE) > 0) {
                problem = HoldingProblem.LARGE_MOVE;
            } else {
                problem = null;
            }
            BigDecimal growth = problem != null ? null : closes == null ? BigDecimal.ONE
                    : quote.previousClose().divide(closes.get(isin), PRECISION);
            return new Share(holding, quote, growth, stockReturn, problem);
        }

        /**
         * A dividend matters only on its own day, when the price falls by about its amount. A change in the number of
         * shares also makes the price of the disclosure day incomparable.
         */
        private static boolean isDisturbed(List<Action> actions, LocalDate comparedFrom, LocalDate today) {
            return actions.stream().anyMatch(action -> action.exDate().equals(today)
                    || action.changesShares() && !action.exDate().isBefore(comparedFrom)
                    && !action.exDate().isAfter(today));
        }

        BigDecimal disclosedWeight() {
            return holding.weight();
        }

        /** @param averageGrowth used when this share has none of its own */
        BigDecimal grownWeight(BigDecimal averageGrowth) {
            return holding.weight().multiply(growth == null ? averageGrowth : growth, PRECISION);
        }

        EstimatedHolding result(BigDecimal weight, BigDecimal contribution) {
            return new EstimatedHolding(holding.name(), holding.isin(), quote == null ? null : quote.symbol(),
                    holding.industry(), disclosedWeight(), stored(weight), quote == null ? null : quote.price(),
                    quote == null ? null : quote.priceAt(),
                    quote == null ? null : quote.previousClose(), stored(stockReturn), stored(contribution), problem);
        }
    }
}
