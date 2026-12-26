package com.fundpulse.marketoverview.domain;

import com.fundpulse.fund.api.FundCatalog.Category;
import com.fundpulse.fund.api.FundCatalog.PlanDescription;
import com.fundpulse.performance.api.FundReturns.PlanReturns;
import com.fundpulse.performance.api.FundReturns.Result;
import com.fundpulse.shared.api.Median;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The median official return of the Direct Growth plans of one category, following section 10 of PERF-1 in
 * docs/FINANCIAL_CALCULATIONS.md.
 *
 * @param funds plans of the category, with or without a return
 */
public record CategoryReturns(Category category, int funds, List<PeriodMedian> periods) {

    private static final int DECIMALS = 4;

    /**
     * @param percent      per year for periods longer than one year. Null when no fund has a return
     * @param funds        funds with a return over the period
     * @param largeChanges those of them with a NAV more than 20% away from the one before it
     */
    public record PeriodMedian(String period, boolean annualised, BigDecimal percent, int funds, int largeChanges) {
    }

    /** By group and name. Funds without a known category are left out. */
    static List<CategoryReturns> of(List<PlanDescription> plans, Map<String, PlanReturns> returns) {
        Map<Category, List<PlanReturns>> byCategory = plans.stream().filter(plan -> plan.category() != null)
                .collect(Collectors.groupingBy(PlanDescription::category,
                        Collectors.mapping(plan -> returns.get(plan.profile().schemeCode()), Collectors.toList())));
        return byCategory.entrySet().stream()
                .map(entry -> new CategoryReturns(entry.getKey(), entry.getValue().size(), medians(entry.getValue())))
                .sorted(Comparator.comparing((CategoryReturns result) -> result.category().group(),
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(result -> result.category().name())
                        .thenComparing(result -> result.category().code()))
                .toList();
    }

    private static List<PeriodMedian> medians(List<PlanReturns> plans) {
        // In the order of the periods, which is the same for every plan.
        Map<String, List<Result>> byPeriod = plans.stream().flatMap(plan -> plan.periods().stream())
                .collect(Collectors.groupingBy(Result::period, LinkedHashMap::new, Collectors.toList()));
        return byPeriod.entrySet().stream().map(entry -> {
            List<Result> found = entry.getValue().stream().filter(result -> result.unavailable() == null).toList();
            BigDecimal median = Median.of(found.stream()
                    .map(result -> result.annualised() != null ? result.annualised() : result.percent()).toList());
            return new PeriodMedian(entry.getKey(), found.stream().anyMatch(result -> result.annualised() != null),
                    median == null ? null : median.setScale(DECIMALS, RoundingMode.HALF_EVEN), found.size(),
                    (int) found.stream().filter(Result::largeChange).count());
        }).toList();
    }
}
