package com.fundpulse.sector.domain;

import com.fundpulse.fund.api.FundCatalog;
import com.fundpulse.fund.api.FundCatalog.PlanDescription;
import com.fundpulse.fund.api.FundCatalog.Selection;
import com.fundpulse.holdings.api.DisclosedPortfolios;
import com.fundpulse.holdings.api.DisclosedPortfolios.DisclosedPortfolio;
import com.fundpulse.holdings.api.DisclosedPortfolios.Missing;
import com.fundpulse.holdings.api.IndustryChanges;
import com.fundpulse.holdings.api.IndustryChanges.Compared;
import com.fundpulse.holdings.api.PortfolioFigures;
import com.fundpulse.holdings.api.PortfolioFigures.Industry;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.shared.api.ResourceNotFoundException;
import com.fundpulse.sourcing.api.DataProvider;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Describes which sectors funds hold, from their latest disclosed portfolios. It never says what is a good mix. */
@Service
@Transactional(readOnly = true)
public class SectorService {

    private final FundCatalog catalog;
    private final DisclosedPortfolios portfolios;
    private final IndustryChanges changes;
    private final Clock clock;

    SectorService(FundCatalog catalog, DisclosedPortfolios portfolios, IndustryChanges changes, Clock clock) {
        this.catalog = catalog;
        this.portfolios = portfolios;
        this.changes = changes;
        this.clock = clock;
    }

    /** One fund, with the changes since the portfolio before. */
    public Sectors ofPlan(String schemeCode) {
        PlanDescription plan = catalog.describe(List.of(schemeCode)).get(schemeCode);
        if (plan == null) {
            throw new ResourceNotFoundException("No fund with the scheme code " + schemeCode + " is available.");
        }
        SectorFund fund = funds(List.of(plan)).getFirst();
        Compared compared = fund.profile() == null ? new Compared(null, List.of(), List.of())
                : changes.latest(schemeCode);
        return new Sectors(fund, compared, sources(Stream.concat(
                Stream.of(fund.source()).filter(Objects::nonNull), compared.sources().stream())));
    }

    /** Two to five funds. An unknown code is reported, so that the rest of a shared link works. */
    public SectorComparison compare(List<String> schemeCodes) {
        Selection known = catalog.select("schemeCodes", schemeCodes);
        List<SectorFund> funds = funds(known.plans());
        return new SectorComparison(funds, known.unknown(), rows(funds), warnings(funds), sources(Stream.concat(
                known.plans().stream().flatMap(plan -> plan.sources().stream()),
                funds.stream().map(SectorFund::source).filter(Objects::nonNull))));
    }

    private List<SectorFund> funds(List<PlanDescription> plans) {
        LocalDate today = MarketTime.dateOf(clock.instant());
        Map<Long, DisclosedPortfolio> disclosed = portfolios.latestBefore(
                plans.stream().map(plan -> plan.profile().schemeId()).collect(Collectors.toSet()), today.plusDays(1));
        return plans.stream().map(plan -> {
            DisclosedPortfolio portfolio = disclosed.get(plan.profile().schemeId());
            if (portfolio == null) {
                return new SectorFund(plan, null, 0, false, null, null,
                        portfolios.whyMissing(plan.profile().amcId()));
            }
            long age = ChronoUnit.DAYS.between(portfolio.asOf(), today);
            return new SectorFund(plan, portfolio.asOf(), age, age > DisclosedPortfolios.REPLACED_WITHIN_DAYS,
                    portfolio.source(), SectorProfile.of(portfolio.holdings()), null);
        }).toList();
    }

    /** Names that differ only in letter case or spaces are one sector. Shares without a sector are never matched. */
    static List<SectorRow> rows(List<SectorFund> funds) {
        Map<String, String> names = new LinkedHashMap<>();
        List<Map<String, BigDecimal>> weights = new ArrayList<>();
        for (SectorFund fund : funds) {
            Map<String, BigDecimal> own = new LinkedHashMap<>();
            if (fund.profile() != null) {
                for (Industry sector : fund.profile().sectors()) {
                    if (SectorProfile.hasName(sector)) {
                        String key = PortfolioFigures.nameKey(sector.name());
                        names.putIfAbsent(key, sector.name());
                        own.put(key, sector.weight());
                    }
                }
            }
            weights.add(own);
        }
        long disclosed = funds.stream().filter(fund -> fund.profile() != null).count();
        return names.entrySet().stream().map(name -> {
            List<BigDecimal> cells = new ArrayList<>();
            weights.forEach(own -> cells.add(own.get(name.getKey())));
            List<BigDecimal> known = cells.stream().filter(Objects::nonNull).toList();
            return new SectorRow(name.getValue(), cells, disclosed > 1 && known.size() == disclosed
                    ? max(known).subtract(known.stream().min(Comparator.naturalOrder()).orElseThrow()) : null);
        }).sorted(Comparator.comparing((SectorRow row) -> max(row.weights())).reversed()
                .thenComparing(SectorRow::name)).toList();
    }

    private static BigDecimal max(Collection<BigDecimal> weights) {
        return weights.stream().filter(Objects::nonNull).max(Comparator.naturalOrder()).orElseThrow();
    }

    private static Set<Warning> warnings(List<SectorFund> funds) {
        Set<Warning> warnings = EnumSet.noneOf(Warning.class);
        List<SectorFund> disclosed = funds.stream().filter(fund -> fund.profile() != null).toList();
        if (disclosed.stream().map(SectorFund::asOf).distinct().count() > 1) {
            warnings.add(Warning.DIFFERENT_PORTFOLIO_DATES);
        }
        if (disclosed.stream().filter(fund -> !fund.profile().sectors().isEmpty())
                .map(fund -> fund.plan().amcCode()).distinct().count() > 1) {
            warnings.add(Warning.DIFFERENT_INDUSTRY_NAMES);
        }
        if (funds.stream().map(fund -> fund.plan().profile().schemeId()).distinct().count() < funds.size()) {
            warnings.add(Warning.SAME_FUND);
        }
        return warnings;
    }

    private static List<DataProvider> sources(Stream<DataProvider> sources) {
        return sources.distinct().sorted(Comparator.comparing(DataProvider::code)).toList();
    }

    /** Why the sectors of several funds are not like-for-like. */
    public enum Warning {
        DIFFERENT_PORTFOLIO_DATES,
        /** The names are those of different fund houses, which need not mean the same. */
        DIFFERENT_INDUSTRY_NAMES,
        SAME_FUND
    }

    /**
     * @param asOf    the day the portfolio was held, or null without one
     * @param overdue whether a newer portfolio should have arrived
     * @param profile null when missing says why
     */
    public record SectorFund(PlanDescription plan, LocalDate asOf, long ageDays, boolean overdue, DataProvider source,
            SectorProfile profile, Missing missing) {
    }

    public record Sectors(SectorFund fund, Compared changes, List<DataProvider> sources) {
    }

    /**
     * @param weights one for each fund, in their order. Null when the fund's portfolio does not name the sector
     * @param spread  largest minus smallest weight, or null unless every disclosed portfolio names the sector
     */
    public record SectorRow(String name, List<BigDecimal> weights, BigDecimal spread) {
    }

    public record SectorComparison(List<SectorFund> funds, List<String> unknownCodes, List<SectorRow> sectors,
            Set<Warning> warnings, List<DataProvider> sources) {
    }
}
