package com.fundpulse.overlap.api;

import com.fundpulse.holdings.api.AssetClass;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedHolding;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * How much of two disclosed portfolios is in the same Indian shares: the sum of the smaller of the two weights of each
 * share that both hold. The method is in docs/FINANCIAL_CALCULATIONS.md. Cash, debt and foreign shares never count.
 *
 * @param weight        fraction of net assets, or null when a portfolio has no shares that could be matched
 * @param stocks        shares in both portfolios with both weights known, the largest shared weight first
 * @param withoutWeight shares in both portfolios that do not count, because a weight is not known
 */
public record PairOverlap(BigDecimal weight, List<CommonStock> stocks, int withoutWeight) {

    /** @param name as in the first portfolio, or else the second. Null when neither has one */
    public record CommonStock(String isin, String name, BigDecimal firstWeight, BigDecimal secondWeight) {

        public BigDecimal shared() {
            return firstWeight.min(secondWeight);
        }
    }

    public static PairOverlap between(List<DisclosedHolding> first, List<DisclosedHolding> second) {
        Map<String, Position> firstShares = shares(first);
        Map<String, Position> secondShares = shares(second);
        if (firstShares.isEmpty() || secondShares.isEmpty()) {
            return new PairOverlap(null, List.of(), 0);
        }
        List<CommonStock> stocks = new ArrayList<>();
        int withoutWeight = 0;
        for (Map.Entry<String, Position> share : firstShares.entrySet()) {
            Position one = share.getValue();
            Position other = secondShares.get(share.getKey());
            if (other == null) {
                continue;
            }
            if (one.weight() == null || other.weight() == null) {
                withoutWeight++;
            } else {
                stocks.add(new CommonStock(share.getKey(), one.name() != null ? one.name() : other.name(),
                        one.weight(), other.weight()));
            }
        }
        stocks.sort(Comparator.comparing(CommonStock::shared).reversed().thenComparing(CommonStock::isin));
        return new PairOverlap(stocks.stream().map(CommonStock::shared).reduce(BigDecimal.ZERO, BigDecimal::add),
                List.copyOf(stocks), withoutWeight);
    }

    /** One position for each ISIN, because a file can list a share twice. Short positions are not holdings. */
    private static Map<String, Position> shares(List<DisclosedHolding> holdings) {
        Map<String, Position> shares = new HashMap<>();
        holdings.stream()
                .filter(holding -> holding.assetClass() == AssetClass.EQUITY && holding.isin() != null)
                .forEach(holding -> shares.merge(holding.isin(), new Position(holding.name(), holding.weight()),
                        Position::plus));
        shares.values().removeIf(share -> share.weight() != null && share.weight().signum() <= 0);
        return shares;
    }

    /** @param weight null when the weight of any of its lines is not known */
    private record Position(String name, BigDecimal weight) {

        Position plus(Position other) {
            return new Position(name != null ? name : other.name,
                    weight == null || other.weight == null ? null : weight.add(other.weight));
        }
    }
}
