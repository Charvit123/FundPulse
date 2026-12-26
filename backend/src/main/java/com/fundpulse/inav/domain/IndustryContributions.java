package com.fundpulse.inav.domain;

import com.fundpulse.holdings.api.PortfolioFigures;
import com.fundpulse.inav.domain.Estimate.EstimatedHolding;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * The contributions of the shares added up by industry, as SECT-1 in docs/FINANCIAL_CALCULATIONS.md defines it. Together
 * they are the positive and negative parts of {@link Contributions}. What is assumed for shares without a usable price
 * is not given to any industry.
 *
 * @param complete   whether enough shares have an industry. Otherwise the list is empty
 * @param industries from the largest rise to the largest fall, and those without a price last
 */
public record IndustryContributions(boolean complete, List<Part> industries) {

    static final IndustryContributions NONE = new IndustryContributions(false, List.of());

    /** Below this, the average return says too little about the industry. The same limit as for a whole fund. */
    private static final BigDecimal MINIMUM_PRICED = new BigDecimal("0.85");

    /**
     * @param name         in the fund house's words, or null for shares whose industry is not given
     * @param weight       of all its shares at the previous close
     * @param pricedWeight of those with a usable price
     * @param contribution null when none of its shares has a usable price
     * @param averageReturn of its priced shares by weight, or null when they are less than 85% of it
     */
    public record Part(String name, int priced, int unpriced, BigDecimal weight, BigDecimal pricedWeight,
            BigDecimal contribution, BigDecimal averageReturn) {
    }

    static IndustryContributions of(List<EstimatedHolding> holdings) {
        Map<String, List<EstimatedHolding>> groups = new LinkedHashMap<>();
        holdings.forEach(holding -> groups.computeIfAbsent(PortfolioFigures.nameKey(holding.industry()),
                key -> new ArrayList<>()).add(holding));
        List<EstimatedHolding> unnamed = groups.getOrDefault(PortfolioFigures.nameKey(null), List.of());
        BigDecimal all = sum(holdings, EstimatedHolding::weight);
        if (!PortfolioFigures.areIndustriesComplete(all.subtract(sum(unnamed, EstimatedHolding::weight)), all)) {
            return NONE;
        }
        return new IndustryContributions(true, groups.values().stream().map(IndustryContributions::part)
                .sorted(Comparator.comparing(Part::contribution, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(Part::name, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList());
    }

    private static Part part(List<EstimatedHolding> holdings) {
        List<EstimatedHolding> priced = holdings.stream().filter(holding -> holding.problem() == null).toList();
        BigDecimal weight = sum(holdings, EstimatedHolding::weight);
        BigDecimal pricedWeight = sum(priced, EstimatedHolding::weight);
        BigDecimal contribution = priced.isEmpty() ? null : sum(priced, EstimatedHolding::contribution);
        return new Part(holdings.getFirst().industry(), priced.size(), holdings.size() - priced.size(), weight,
                pricedWeight, contribution,
                isRepresentative(pricedWeight, weight) ? contribution.divide(pricedWeight, MathContext.DECIMAL128) : null);
    }

    /** Whether enough of an industry has a usable price to give an average change. */
    static boolean isRepresentative(BigDecimal pricedWeight, BigDecimal weight) {
        return pricedWeight.signum() > 0 && pricedWeight.compareTo(weight.multiply(MINIMUM_PRICED)) >= 0;
    }

    private static BigDecimal sum(Collection<EstimatedHolding> holdings, Function<EstimatedHolding, BigDecimal> value) {
        return holdings.stream().map(value).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
