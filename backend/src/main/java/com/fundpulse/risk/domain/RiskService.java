package com.fundpulse.risk.domain;

import com.fundpulse.fund.api.FundCatalog;
import com.fundpulse.fund.api.FundCatalog.PlanDescription;
import com.fundpulse.marketdata.api.ReferenceSeries;
import com.fundpulse.marketdata.api.ReferenceSeries.RiskFreeRates;
import com.fundpulse.marketdata.api.ReferenceSeries.TotalReturnLevels;
import com.fundpulse.officialnav.api.NavPoint;
import com.fundpulse.performance.api.ReturnHistory;
import com.fundpulse.performance.api.ReturnHistory.Histories;
import com.fundpulse.performance.api.ReturnHistory.PlanHistory;
import com.fundpulse.performance.api.Unavailable;
import com.fundpulse.risk.api.FundRisk;
import com.fundpulse.risk.api.RiskMetric;
import com.fundpulse.risk.api.RiskPeriod;
import com.fundpulse.sourcing.api.DataProvider;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads the series that the metrics need and leaves the calculation to {@link RiskCalculator}. */
@Service
@Transactional(readOnly = true)
public class RiskService implements FundRisk {

    private final ReturnHistory history;
    private final FundCatalog catalog;
    private final ReferenceSeries references;

    RiskService(ReturnHistory history, FundCatalog catalog, ReferenceSeries references) {
        this.history = history;
        this.catalog = catalog;
        this.references = references;
    }

    @Override
    public ComparedRisk compare(List<String> schemeCodes, Collection<RiskPeriod> periods) {
        Histories histories = history.histories(schemeCodes, RiskCalculator.DAYS_NEEDED);
        Map<String, PlanDescription> descriptions = catalog.describe(schemeCodes);
        LocalDate end = histories.endDate();
        Map<Long, TotalReturnLevels> levels = end == null ? Map.of() : references.totalReturnLevels(
                descriptions.values().stream().map(PlanDescription::benchmarkId).filter(Objects::nonNull)
                        .collect(Collectors.toSet()), end.minusDays(RiskCalculator.DAYS_NEEDED), end);
        RiskFreeRates rates = end == null ? null : references.riskFreeRates(
                end.minusDays(RiskCalculator.DAYS_NEEDED + RiskCalculator.MAX_RATE_AGE_DAYS), end).orElse(null);

        Set<DataProvider> sources = new LinkedHashSet<>();
        List<PlanRisk> plans = histories.plans().stream().map(plan -> {
            PlanDescription description = descriptions.get(plan.plan().schemeCode());
            TotalReturnLevels own = description.benchmarkId() == null ? null : levels.get(description.benchmarkId());
            if (plan.unavailable() != null) {
                return new PlanRisk(plan.plan(), plan.firstNavDate(), description.benchmark(), own != null,
                        plan.unavailable(), List.of());
            }
            RiskCalculator calculator = calculator(plan, description, own, rates);
            List<PeriodRisk> results = periods.stream()
                    .map(period -> calculator.calculate(period, RiskCalculator.lastFriday(end))).toList();
            addSources(sources, results, plan.navs(), own, rates);
            return new PlanRisk(plan.plan(), plan.firstNavDate(), description.benchmark(), own != null, null, results);
        }).toList();
        return new ComparedRisk(plans, rates == null ? null : rates.name(),
                sources.stream().sorted(Comparator.comparing(DataProvider::code)).toList());
    }

    /** How far one plan was below its highest NAV so far, on each day of the period. */
    public FallHistory falls(String schemeCode, RiskPeriod period) {
        Histories histories = history.histories(List.of(schemeCode), RiskCalculator.DAYS_NEEDED);
        PlanHistory plan = histories.plans().getFirst();
        if (plan.unavailable() != null) {
            return new FallHistory(null, plan.unavailable(), List.of());
        }
        PlanDescription description = catalog.describe(List.of(schemeCode)).get(schemeCode);
        Falls falls = calculator(plan, description, null, null)
                .falls(period, RiskCalculator.lastFriday(histories.endDate()));
        return new FallHistory(falls, null, falls == null ? List.of() : navSources(plan.navs()));
    }

    private static RiskCalculator calculator(
            PlanHistory plan, PlanDescription description, TotalReturnLevels levels, RiskFreeRates rates) {
        return new RiskCalculator(plan.navs(), plan.firstNavDate(), plan.largeChanges(),
                description.benchmarkId() != null, levels, rates);
    }

    /** Only sources that a shown figure was calculated from. */
    private static void addSources(Set<DataProvider> sources, List<PeriodRisk> results, List<NavPoint> navs,
            TotalReturnLevels levels, RiskFreeRates rates) {
        List<RiskMetric> shown = results.stream().flatMap(result -> result.metrics().stream())
                .filter(metric -> metric.value() != null).map(MetricValue::metric).distinct().toList();
        if (!shown.isEmpty()) {
            sources.addAll(navSources(navs));
        }
        if (shown.stream().anyMatch(RiskMetric::needsBenchmark)) {
            sources.addAll(levels.sources());
        }
        if (shown.stream().anyMatch(RiskMetric::needsRiskFreeRate)) {
            sources.add(rates.source());
        }
    }

    private static List<DataProvider> navSources(List<NavPoint> navs) {
        return navs.stream().map(NavPoint::source).distinct().toList();
    }

    /**
     * @param falls       null when unavailable says why, or when the period has too few NAVs and both are null
     * @param unavailable why the plan has no figures at all
     */
    public record FallHistory(Falls falls, Unavailable unavailable, List<DataProvider> sources) {
    }
}
