package com.fundpulse.inav.domain;

import com.fundpulse.holdings.api.PortfolioFigures;
import com.fundpulse.inav.api.MarketEstimates.SectorDay;
import com.fundpulse.inav.api.MarketEstimates.SectorMovement;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Adds up the sectors of many funds. Each fund counts the same, because no source of fund sizes is approved. */
public final class SectorMovements {

    private SectorMovements() {
    }

    /**
     * The shares of one industry name in one estimate.
     *
     * @param industry     null for shares without one
     * @param weight       of all of them, as a fraction of the fund
     * @param pricedWeight of those with a usable price
     * @param contribution of those with a usable price
     */
    public record Part(long estimateId, String industry, BigDecimal weight, BigDecimal pricedWeight,
            BigDecimal contribution) {
    }

    static SectorDay of(Collection<Part> parts) {
        Map<Long, List<Part>> byFund = parts.stream().collect(Collectors.groupingBy(Part::estimateId));
        List<List<Part>> included = byFund.values().stream().filter(SectorMovements::isComplete).toList();
        Map<String, List<Part>> bySector = new TreeMap<>();
        included.stream().flatMap(List::stream).filter(part -> !key(part).isEmpty())
                .forEach(part -> bySector.computeIfAbsent(key(part), name -> new ArrayList<>()).add(part));
        return new SectorDay(included.size(), byFund.size() - included.size(), bySector.values().stream()
                .map(sector -> movement(sector, included.size()))
                .sorted(Comparator.comparing(SectorMovement::averageWeight).reversed()
                        .thenComparing(SectorMovement::name))
                .toList());
    }

    private static boolean isComplete(List<Part> fund) {
        return PortfolioFigures.areIndustriesComplete(
                sum(fund.stream().filter(part -> !key(part).isEmpty()).toList(), Part::weight),
                sum(fund, Part::weight));
    }

    private static SectorMovement movement(List<Part> sector, int funds) {
        BigDecimal weight = sum(sector, Part::weight);
        BigDecimal priced = sum(sector, Part::pricedWeight);
        return new SectorMovement(
                // Spellings that differ only in letter case or spaces. One of them is always chosen the same way.
                sector.stream().map(Part::industry).min(Comparator.naturalOrder()).orElseThrow().strip(),
                (int) sector.stream().map(Part::estimateId).distinct().count(),
                weight.divide(BigDecimal.valueOf(funds), MathContext.DECIMAL128),
                IndustryContributions.isRepresentative(priced, weight)
                        ? sum(sector, Part::contribution).divide(priced, MathContext.DECIMAL128) : null);
    }

    private static String key(Part part) {
        return PortfolioFigures.nameKey(part.industry());
    }

    private static BigDecimal sum(Collection<Part> parts, Function<Part, BigDecimal> value) {
        return parts.stream().map(value).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
