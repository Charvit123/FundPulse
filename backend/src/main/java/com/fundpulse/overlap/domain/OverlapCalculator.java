package com.fundpulse.overlap.domain;

import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedHolding;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedPortfolio;
import com.fundpulse.holdings.api.PortfolioFigures;
import com.fundpulse.holdings.api.PortfolioFigures.Industry;
import com.fundpulse.marketdata.api.SecurityEvents;
import com.fundpulse.marketdata.api.SecurityHistory;
import com.fundpulse.overlap.api.PairOverlap;
import com.fundpulse.overlap.api.PairOverlap.CommonSector;
import com.fundpulse.overlap.api.PairOverlap.CommonStock;
import com.fundpulse.overlap.api.PortfolioOverlaps;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;

@Service
class OverlapCalculator implements PortfolioOverlaps {

    private final SecurityHistory history;

    OverlapCalculator(SecurityHistory history) {
        this.history = history;
    }

    @Override
    public List<Pair> pairs(List<Fund> funds) {
        SecurityEvents events = history.events();
        List<Pair> pairs = new ArrayList<>();
        for (int i = 0; i < funds.size(); i++) {
            for (int j = i + 1; j < funds.size(); j++) {
                pairs.add(pair(funds.get(i), funds.get(j), events));
            }
        }
        return pairs;
    }

    private static Pair pair(Fund first, Fund second, SecurityEvents events) {
        PairOverlap overlap = first.portfolio() == null || second.portfolio() == null ? null
                : between(first.portfolio(), second.portfolio(), events);
        return new Pair(first.schemeCode(), second.schemeCode(), first.schemeId() == second.schemeId(),
                overlap == null ? OverlapUnavailable.NO_PORTFOLIO
                        : overlap.weight() == null ? OverlapUnavailable.NO_SHARES : null, overlap);
    }

    /** Only the two dates decide which events apply, so other funds beside them never change the figure. */
    private static PairOverlap between(DisclosedPortfolio first, DisclosedPortfolio second, SecurityEvents events) {
        return between(first.holdings(), second.holdings(), events,
                first.asOf().isAfter(second.asOf()) ? first.asOf() : second.asOf());
    }

    static PairOverlap between(
            List<DisclosedHolding> first, List<DisclosedHolding> second, SecurityEvents events, LocalDate day) {
        List<CommonSector> sectors = sectors(first, second);
        BigDecimal sectorWeight = sectors == null ? null : sum(sectors.stream().map(CommonSector::shared));
        List<CommonSector> knownSectors = sectors == null ? List.of() : sectors;

        Map<String, SharePosition> firstShares = SharePosition.of(first, events, day);
        Map<String, SharePosition> secondShares = SharePosition.of(second, events, day);
        if (firstShares.isEmpty() || secondShares.isEmpty()) {
            return new PairOverlap(null, null, null, List.of(), 0, sectorWeight, knownSectors);
        }
        List<CommonStock> stocks = new ArrayList<>();
        int withoutWeight = 0;
        for (Map.Entry<String, SharePosition> share : firstShares.entrySet()) {
            SharePosition one = share.getValue();
            SharePosition other = secondShares.get(share.getKey());
            if (other == null) {
                continue;
            }
            if (one.weight() == null || other.weight() == null) {
                withoutWeight++;
            } else {
                stocks.add(new CommonStock(share.getKey(), one.name() != null ? one.name() : other.name(),
                        one.weight(), other.weight(), SharePosition.events(Stream.of(one, other))));
            }
        }
        stocks.sort(Comparator.comparing(CommonStock::shared).reversed().thenComparing(CommonStock::isin));
        return new PairOverlap(sum(stocks.stream().map(CommonStock::shared)),
                sum(stocks.stream().map(CommonStock::firstWeight)),
                sum(stocks.stream().map(CommonStock::secondWeight)), List.copyOf(stocks), withoutWeight,
                sectorWeight, knownSectors);
    }

    /** Null when a portfolio names no industries. Shares without an industry name are never matched. */
    private static List<CommonSector> sectors(List<DisclosedHolding> first, List<DisclosedHolding> second) {
        Map<String, Industry> firstIndustries = industries(first);
        Map<String, Industry> secondIndustries = industries(second);
        if (firstIndustries.isEmpty() || secondIndustries.isEmpty()) {
            return null;
        }
        return firstIndustries.entrySet().stream()
                .filter(industry -> secondIndustries.containsKey(industry.getKey()))
                .map(industry -> new CommonSector(industry.getValue().name(), industry.getValue().weight(),
                        secondIndustries.get(industry.getKey()).weight()))
                .sorted(Comparator.comparing(CommonSector::shared).reversed().thenComparing(CommonSector::name))
                .toList();
    }

    private static Map<String, Industry> industries(List<DisclosedHolding> holdings) {
        return PortfolioFigures.of(holdings).industries().stream()
                .filter(industry -> !PortfolioFigures.nameKey(industry.name()).isEmpty()
                        && industry.weight().signum() > 0)
                .collect(Collectors.toMap(industry -> PortfolioFigures.nameKey(industry.name()), Function.identity()));
    }

    private static BigDecimal sum(Stream<BigDecimal> weights) {
        return weights.reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
