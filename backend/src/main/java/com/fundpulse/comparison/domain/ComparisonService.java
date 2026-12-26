package com.fundpulse.comparison.domain;

import com.fundpulse.fund.api.FundCatalog;
import com.fundpulse.fund.api.FundCatalog.PlanDescription;
import com.fundpulse.fund.api.FundCatalog.Selection;
import com.fundpulse.holdings.api.DisclosedPortfolios;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedPortfolio;
import com.fundpulse.holdings.api.DisclosedPortfolios.Missing;
import com.fundpulse.holdings.api.PortfolioFigures;
import com.fundpulse.officialnav.api.NavPoint;
import com.fundpulse.officialnav.api.OfficialNavReader;
import com.fundpulse.overlap.api.PortfolioOverlaps;
import com.fundpulse.overlap.api.PortfolioOverlaps.Fund;
import com.fundpulse.overlap.api.PortfolioOverlaps.Pair;
import com.fundpulse.performance.api.FundReturns;
import com.fundpulse.performance.api.FundReturns.Compared;
import com.fundpulse.performance.api.FundReturns.ComparedGrowth;
import com.fundpulse.performance.api.FundReturns.GrowthPeriod;
import com.fundpulse.performance.api.FundReturns.PlanReturns;
import com.fundpulse.risk.api.FundRisk;
import com.fundpulse.risk.api.FundRisk.ComparedRisk;
import com.fundpulse.risk.api.FundRisk.PlanRisk;
import com.fundpulse.risk.api.RiskPeriod;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.sourcing.api.DataProvider;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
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

    private static final String CODES = "schemeCodes";

    private final FundCatalog catalog;
    private final OfficialNavReader navs;
    private final FundReturns returns;
    private final FundRisk risk;
    private final DisclosedPortfolios portfolios;
    private final PortfolioOverlaps overlaps;
    private final Clock clock;

    ComparisonService(FundCatalog catalog, OfficialNavReader navs, FundReturns returns, FundRisk risk,
            DisclosedPortfolios portfolios, PortfolioOverlaps overlaps, Clock clock) {
        this.catalog = catalog;
        this.navs = navs;
        this.returns = returns;
        this.risk = risk;
        this.portfolios = portfolios;
        this.overlaps = overlaps;
        this.clock = clock;
    }

    /** Funds are in the order of the codes. An unknown code is reported, so that the rest of a shared link works. */
    public Comparison compare(List<String> schemeCodes, Set<ComparedField> fields) {
        Selection known = catalog.select(CODES, schemeCodes);
        LocalDate today = MarketTime.dateOf(clock.instant());
        Map<Long, NavPoint> latestNavs = fields.contains(ComparedField.OFFICIAL_NAV) ? latestNavs(known, today)
                : Map.of();
        Compared compared = fields.contains(ComparedField.RETURNS) ? returns.compare(known.codes()) : null;
        Map<String, PlanReturns> returnsByCode = compared == null ? Map.of() : compared.plans().stream()
                .collect(Collectors.toMap(PlanReturns::schemeCode, Function.identity()));
        ComparedRisk measured = fields.contains(ComparedField.RISK)
                ? risk.compare(known.codes(), List.of(RiskPeriod.values())) : null;
        Map<String, PlanRisk> riskByCode = measured == null ? Map.of() : measured.plans().stream()
                .collect(Collectors.toMap(plan -> plan.plan().schemeCode(), Function.identity()));
        boolean needsPortfolios = fields.contains(ComparedField.PORTFOLIO) || fields.contains(ComparedField.OVERLAP);
        Map<Long, DisclosedPortfolio> disclosed = needsPortfolios ? portfolios.latestBefore(known.plans().stream()
                .map(plan -> plan.profile().schemeId()).collect(Collectors.toSet()), today.plusDays(1)) : Map.of();

        List<ComparedFund> funds = known.plans().stream().map(plan -> {
            DisclosedPortfolio portfolio = disclosed.get(plan.profile().schemeId());
            return new ComparedFund(plan, latestNavs.get(plan.profile().id()),
                    returnsByCode.get(plan.profile().schemeCode()), riskByCode.get(plan.profile().schemeCode()),
                    portfolio == null ? null : portfolio(portfolio, today),
                    needsPortfolios && portfolio == null ? portfolios.whyMissing(plan.profile().amcId()) : null);
        }).toList();
        List<Pair> pairs = fields.contains(ComparedField.OVERLAP) ? overlaps.pairs(known.plans().stream()
                .map(plan -> new Fund(plan.profile().schemeCode(), plan.profile().schemeId(),
                        disclosed.get(plan.profile().schemeId()))).toList()) : List.of();
        return new Comparison(funds, known.unknown(), compared == null ? null : compared.endDate(),
                pairs, ComparisonWarning.of(funds), sources(Stream.of(
                        known.plans().stream().flatMap(plan -> plan.sources().stream()),
                        latestNavs.values().stream().map(NavPoint::source),
                        compared == null ? Stream.<DataProvider>empty() : compared.sources().stream(),
                        measured == null ? Stream.<DataProvider>empty() : measured.sources().stream(),
                        disclosed.values().stream().map(DisclosedPortfolio::source),
                        pairs.stream().flatMap(pair -> pair.sources().stream())).flatMap(Function.identity())));
    }

    public ComparedGrowth growth(List<String> schemeCodes, GrowthPeriod period) {
        return returns.growth(catalog.select(CODES, schemeCodes).codes(), period);
    }

    private Map<Long, NavPoint> latestNavs(Selection known, LocalDate today) {
        return navs.onOrBefore(known.plans().stream().map(plan -> plan.profile().id()).toList(), List.of(today))
                .entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().get(today)));
    }

    private static Portfolio portfolio(DisclosedPortfolio portfolio, LocalDate today) {
        long age = ChronoUnit.DAYS.between(portfolio.asOf(), today);
        return new Portfolio(portfolio.asOf(), age, age > DisclosedPortfolios.REPLACED_WITHIN_DAYS,
                PortfolioFigures.of(portfolio.holdings()));
    }

    private static List<DataProvider> sources(Stream<DataProvider> sources) {
        return sources.distinct().sorted(Comparator.comparing(DataProvider::code)).toList();
    }

    /**
     * @param nav       the latest official NAV, or null when there is none or it was not asked for
     * @param returns   null when not asked for
     * @param risk      null when not asked for
     * @param portfolio null when there is none or it was not asked for
     * @param missing   why there is no portfolio, or null
     */
    public record ComparedFund(
            PlanDescription plan, NavPoint nav, PlanReturns returns, PlanRisk risk, Portfolio portfolio,
            Missing missing) {
    }

    /**
     * @param asOf    the day the portfolio was held
     * @param overdue whether a newer portfolio should have arrived
     */
    public record Portfolio(LocalDate asOf, long ageDays, boolean overdue, PortfolioFigures figures) {
    }

    /** @param returnsEndDate the last day of every return, or null when there are none */
    public record Comparison(List<ComparedFund> funds, List<String> unknownCodes, LocalDate returnsEndDate,
            List<Pair> overlaps, Set<ComparisonWarning> warnings, List<DataProvider> sources) {
    }
}
