package com.fundpulse.overlap.domain;

import com.fundpulse.fund.api.FundCatalog;
import com.fundpulse.fund.api.FundCatalog.PlanDescription;
import com.fundpulse.fund.api.FundCatalog.Selection;
import com.fundpulse.holdings.api.DisclosedPortfolios;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedPortfolio;
import com.fundpulse.holdings.api.DisclosedPortfolios.Missing;
import com.fundpulse.holdings.api.PortfolioFigures;
import com.fundpulse.marketdata.api.SecurityEvent;
import com.fundpulse.marketdata.api.SecurityEvents;
import com.fundpulse.marketdata.api.SecurityHistory;
import com.fundpulse.overlap.api.PortfolioOverlaps;
import com.fundpulse.overlap.api.PortfolioOverlaps.Fund;
import com.fundpulse.overlap.api.PortfolioOverlaps.Pair;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.sourcing.api.DataProvider;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Compares the latest disclosed portfolios of two to five plans. It describes what they share and never judges it. */
@Service
@Transactional(readOnly = true)
public class OverlapService {

    private final FundCatalog catalog;
    private final DisclosedPortfolios portfolios;
    private final PortfolioOverlaps overlaps;
    private final SecurityHistory history;
    private final Clock clock;

    OverlapService(FundCatalog catalog, DisclosedPortfolios portfolios, PortfolioOverlaps overlaps,
            SecurityHistory history, Clock clock) {
        this.catalog = catalog;
        this.portfolios = portfolios;
        this.overlaps = overlaps;
        this.history = history;
        this.clock = clock;
    }

    public Overlaps overlaps(List<String> schemeCodes) {
        Selection known = catalog.select("schemeCodes", schemeCodes);
        LocalDate today = MarketTime.dateOf(clock.instant());
        Map<Long, DisclosedPortfolio> disclosed = portfolios.latestBefore(known.plans().stream()
                .map(plan -> plan.profile().schemeId()).collect(Collectors.toSet()), today.plusDays(1));

        List<OverlapFund> funds = known.plans().stream().map(plan -> {
            DisclosedPortfolio portfolio = disclosed.get(plan.profile().schemeId());
            return portfolio == null
                    ? new OverlapFund(plan, null, 0, false, null, portfolios.whyMissing(plan.profile().amcId()))
                    : fund(plan, portfolio, today);
        }).toList();
        List<Pair> pairs = overlaps.pairs(known.plans().stream().map(plan -> new Fund(plan.profile().schemeCode(),
                plan.profile().schemeId(), disclosed.get(plan.profile().schemeId()))).toList());
        List<SharedStock> stocks = sharedStocks(known.plans().stream()
                .map(plan -> disclosed.get(plan.profile().schemeId())).toList(), history.events());
        return new Overlaps(funds, known.unknown(), warnings(funds), pairs, stocks, Stream.of(
                        known.plans().stream().flatMap(plan -> plan.sources().stream()),
                        disclosed.values().stream().map(DisclosedPortfolio::source),
                        pairs.stream().flatMap(pair -> pair.sources().stream()),
                        stocks.stream().flatMap(stock -> stock.events().stream()).map(SecurityEvent::source))
                .flatMap(Function.identity()).distinct().sorted(Comparator.comparing(DataProvider::code)).toList());
    }

    private static OverlapFund fund(PlanDescription plan, DisclosedPortfolio portfolio, LocalDate today) {
        long age = ChronoUnit.DAYS.between(portfolio.asOf(), today);
        return new OverlapFund(plan, portfolio.asOf(), age, age > DisclosedPortfolios.REPLACED_WITHIN_DAYS,
                PortfolioFigures.of(portfolio.holdings()), null);
    }

    /** Shares in at least two of the portfolios. Those that most funds hold come first, then those with most weight. */
    static List<SharedStock> sharedStocks(List<DisclosedPortfolio> portfolios, SecurityEvents events) {
        LocalDate latest = portfolios.stream().filter(Objects::nonNull).map(DisclosedPortfolio::asOf)
                .max(Comparator.naturalOrder()).orElse(null);
        List<Map<String, SharePosition>> shares = portfolios.stream().map(portfolio -> portfolio == null
                ? Map.<String, SharePosition>of()
                : SharePosition.of(portfolio.holdings(), events, latest)).toList();

        Set<String> isins = new TreeSet<>();
        shares.forEach(held -> isins.addAll(held.keySet()));
        List<SharedStock> stocks = new ArrayList<>();
        for (String isin : isins) {
            List<SharePosition> positions = new ArrayList<>();
            shares.forEach(held -> positions.add(held.get(isin)));
            List<SharePosition> held = positions.stream().filter(Objects::nonNull).toList();
            if (held.size() > 1) {
                stocks.add(new SharedStock(isin,
                        held.stream().map(SharePosition::name).filter(Objects::nonNull).findFirst().orElse(null),
                        held.size(), positions.stream()
                                .map(position -> position == null ? null : new Held(position.weight())).toList(),
                        SharePosition.events(held.stream())));
            }
        }
        stocks.sort(Comparator.comparingInt(SharedStock::heldBy).thenComparing(SharedStock::total).reversed());
        return stocks;
    }

    private static Set<OverlapWarning> warnings(List<OverlapFund> funds) {
        Set<OverlapWarning> warnings = EnumSet.noneOf(OverlapWarning.class);
        List<OverlapFund> disclosed = funds.stream().filter(fund -> fund.figures() != null).toList();
        if (disclosed.stream().map(OverlapFund::asOf).distinct().count() > 1) {
            warnings.add(OverlapWarning.DIFFERENT_PORTFOLIO_DATES);
        }
        if (disclosed.stream().filter(fund -> !fund.figures().industries().isEmpty())
                .map(fund -> fund.plan().amcCode()).distinct().count() > 1) {
            warnings.add(OverlapWarning.DIFFERENT_INDUSTRY_NAMES);
        }
        if (funds.stream().map(fund -> fund.plan().profile().schemeId()).distinct().count() < funds.size()) {
            warnings.add(OverlapWarning.SAME_FUND);
        }
        return warnings;
    }

    /**
     * @param asOf    the day the portfolio was held, or null without one
     * @param overdue whether a newer portfolio should have arrived
     * @param figures null when there is no portfolio
     * @param missing why there is none, or null
     */
    public record OverlapFund(PlanDescription plan, LocalDate asOf, long ageDays, boolean overdue,
            PortfolioFigures figures, Missing missing) {
    }

    /**
     * @param isin on the latest of the portfolio dates
     * @param held one for each fund, in their order. Null when the fund's portfolio does not have the share
     */
    public record SharedStock(String isin, String name, int heldBy, List<Held> held, List<SecurityEvent> events) {

        private BigDecimal total() {
            return held.stream().filter(Objects::nonNull).map(Held::weight).filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
        }
    }

    /** @param weight fraction of net assets, or null when the portfolio does not say */
    public record Held(BigDecimal weight) {
    }

    public record Overlaps(List<OverlapFund> funds, List<String> unknownCodes, Set<OverlapWarning> warnings,
            List<Pair> pairs, List<SharedStock> stocks, List<DataProvider> sources) {
    }
}
