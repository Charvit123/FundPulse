package com.fundpulse.comparison.domain;

import com.fundpulse.fund.api.FundCatalog;
import com.fundpulse.fund.api.FundCatalog.PlanDescription;
import com.fundpulse.holdings.api.DisclosedPortfolios;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedPortfolio;
import com.fundpulse.holdings.api.DisclosedPortfolios.Missing;
import com.fundpulse.officialnav.api.NavPoint;
import com.fundpulse.officialnav.api.OfficialNavReader;
import com.fundpulse.overlap.api.PairOverlap;
import com.fundpulse.performance.api.FundReturns;
import com.fundpulse.performance.api.FundReturns.Compared;
import com.fundpulse.performance.api.FundReturns.ComparedGrowth;
import com.fundpulse.performance.api.FundReturns.GrowthPeriod;
import com.fundpulse.performance.api.FundReturns.PlanReturns;
import com.fundpulse.shared.api.InvalidInputException;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.shared.api.ResourceNotFoundException;
import com.fundpulse.sourcing.api.DataProvider;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Puts two to five plans side by side. It describes differences and never ranks, scores or recommends. */
@Service
@Transactional(readOnly = true)
public class ComparisonService {

    private final FundCatalog catalog;
    private final OfficialNavReader navs;
    private final FundReturns returns;
    private final DisclosedPortfolios portfolios;
    private final Clock clock;

    ComparisonService(FundCatalog catalog, OfficialNavReader navs, FundReturns returns, DisclosedPortfolios portfolios,
            Clock clock) {
        this.catalog = catalog;
        this.navs = navs;
        this.returns = returns;
        this.portfolios = portfolios;
        this.clock = clock;
    }

    /** Funds are in the order of the codes. An unknown code is reported, so that the rest of a shared link works. */
    public Comparison compare(List<String> schemeCodes, Set<ComparedField> fields) {
        Known known = known(schemeCodes);
        LocalDate today = MarketTime.dateOf(clock.instant());
        Map<Long, NavPoint> latestNavs = fields.contains(ComparedField.OFFICIAL_NAV) ? latestNavs(known, today)
                : Map.of();
        Compared compared = fields.contains(ComparedField.RETURNS) ? returns.compare(known.codes()) : null;
        Map<String, PlanReturns> returnsByCode = compared == null ? Map.of() : compared.plans().stream()
                .collect(Collectors.toMap(PlanReturns::schemeCode, Function.identity()));
        boolean needsPortfolios = fields.contains(ComparedField.PORTFOLIO) || fields.contains(ComparedField.OVERLAP);
        Map<Long, DisclosedPortfolio> disclosed = needsPortfolios ? portfolios.latestBefore(known.plans().stream()
                .map(plan -> plan.profile().schemeId()).collect(Collectors.toSet()), today.plusDays(1)) : Map.of();

        List<ComparedFund> funds = known.plans().stream().map(plan -> {
            DisclosedPortfolio portfolio = disclosed.get(plan.profile().schemeId());
            return new ComparedFund(plan, latestNavs.get(plan.profile().id()),
                    returnsByCode.get(plan.profile().schemeCode()),
                    portfolio == null ? null : portfolio(portfolio, today),
                    needsPortfolios && portfolio == null ? portfolios.whyMissing(plan.profile().amcId()) : null);
        }).toList();
        return new Comparison(funds, known.unknown(), compared == null ? null : compared.endDate(),
                fields.contains(ComparedField.OVERLAP) ? overlaps(known.plans(), disclosed) : List.of(),
                ComparisonWarning.of(funds), sources(Stream.of(
                        known.plans().stream().flatMap(plan -> plan.sources().stream()),
                        latestNavs.values().stream().map(NavPoint::source),
                        compared == null ? Stream.<DataProvider>empty() : compared.sources().stream(),
                        disclosed.values().stream().map(DisclosedPortfolio::source)).flatMap(Function.identity())));
    }

    public ComparedGrowth growth(List<String> schemeCodes, GrowthPeriod period) {
        return returns.growth(known(schemeCodes).codes(), period);
    }

    private Known known(List<String> schemeCodes) {
        Set<String> seen = new HashSet<>();
        schemeCodes.stream().filter(code -> !seen.add(code)).findFirst().ifPresent(code -> {
            throw new InvalidInputException("schemeCodes", "must not have " + code + " more than once");
        });
        Map<String, PlanDescription> found = catalog.describe(schemeCodes);
        if (found.isEmpty()) {
            throw new ResourceNotFoundException(
                    "No fund with the scheme codes " + String.join(", ", schemeCodes) + " is available.");
        }
        return new Known(schemeCodes.stream().filter(found::containsKey).map(found::get).toList(),
                schemeCodes.stream().filter(code -> !found.containsKey(code)).toList());
    }

    private Map<Long, NavPoint> latestNavs(Known known, LocalDate today) {
        return navs.onOrBefore(known.plans().stream().map(plan -> plan.profile().id()).toList(), List.of(today))
                .entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().get(today)));
    }

    private static Portfolio portfolio(DisclosedPortfolio portfolio, LocalDate today) {
        long age = ChronoUnit.DAYS.between(portfolio.asOf(), today);
        return new Portfolio(portfolio.asOf(), age, age > DisclosedPortfolios.REPLACED_WITHIN_DAYS,
                PortfolioFigures.of(portfolio.holdings()));
    }

    /** Every pair once, in the order of the funds. */
    private static List<Pair> overlaps(List<PlanDescription> plans, Map<Long, DisclosedPortfolio> disclosed) {
        List<Pair> pairs = new ArrayList<>();
        for (int i = 0; i < plans.size(); i++) {
            for (int j = i + 1; j < plans.size(); j++) {
                DisclosedPortfolio first = disclosed.get(plans.get(i).profile().schemeId());
                DisclosedPortfolio second = disclosed.get(plans.get(j).profile().schemeId());
                pairs.add(new Pair(plans.get(i).profile().schemeCode(), plans.get(j).profile().schemeCode(),
                        plans.get(i).profile().schemeId() == plans.get(j).profile().schemeId(),
                        first == null || second == null ? null
                                : PairOverlap.between(first.holdings(), second.holdings())));
            }
        }
        return pairs;
    }

    private static List<DataProvider> sources(Stream<DataProvider> sources) {
        return sources.distinct().sorted(Comparator.comparing(DataProvider::code)).toList();
    }

    private record Known(List<PlanDescription> plans, List<String> unknown) {

        List<String> codes() {
            return plans.stream().map(plan -> plan.profile().schemeCode()).toList();
        }
    }

    /**
     * @param nav       the latest official NAV, or null when there is none or it was not asked for
     * @param returns   null when not asked for
     * @param portfolio null when there is none or it was not asked for
     * @param missing   why there is no portfolio, or null
     */
    public record ComparedFund(
            PlanDescription plan, NavPoint nav, PlanReturns returns, Portfolio portfolio, Missing missing) {
    }

    /**
     * @param asOf    the day the portfolio was held
     * @param overdue whether a newer portfolio should have arrived
     */
    public record Portfolio(LocalDate asOf, long ageDays, boolean overdue, PortfolioFigures figures) {
    }

    /** @param overlap null when a fund has no portfolio */
    public record Pair(String first, String second, boolean sameFund, PairOverlap overlap) {
    }

    /** @param returnsEndDate the last day of every return, or null when there are none */
    public record Comparison(List<ComparedFund> funds, List<String> unknownCodes, LocalDate returnsEndDate,
            List<Pair> overlaps, Set<ComparisonWarning> warnings, List<DataProvider> sources) {
    }
}
