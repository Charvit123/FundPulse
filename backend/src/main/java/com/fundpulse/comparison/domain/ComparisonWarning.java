package com.fundpulse.comparison.domain;

import com.fundpulse.comparison.domain.ComparisonService.ComparedFund;
import com.fundpulse.fund.api.FundCatalog.PlanDescription;
import com.fundpulse.performance.api.FundReturns.Result;
import com.fundpulse.performance.api.Unavailable;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Why the figures of several funds are not like-for-like. */
public enum ComparisonWarning {
    DIFFERENT_CATEGORIES,
    DIFFERENT_BENCHMARKS,
    /** Direct and Regular plans, which have different costs. */
    DIFFERENT_PLANS,
    DIFFERENT_OPTIONS,
    /** At least one fund has no known category, benchmark, plan or option, so it cannot be checked. */
    UNKNOWN_DETAILS,
    DIFFERENT_NAV_DATES,
    /** For at least one period, the NAVs used are not from the same days. */
    DIFFERENT_RETURN_DATES,
    /** At least one period has a return for some funds, while others have not existed or been recorded that long. */
    DIFFERENT_HISTORY,
    DIFFERENT_PORTFOLIO_DATES,
    /** Industry names of different fund houses, which need not mean the same. */
    DIFFERENT_INDUSTRY_NAMES,
    /** Two of the plans belong to one fund, so everything about the portfolio is equal. */
    SAME_FUND;

    static Set<ComparisonWarning> of(List<ComparedFund> funds) {
        Set<ComparisonWarning> warnings = EnumSet.noneOf(ComparisonWarning.class);
        List<PlanDescription> plans = funds.stream().map(ComparedFund::plan).toList();
        Map<ComparisonWarning, Function<PlanDescription, Object>> details = Map.of(
                DIFFERENT_CATEGORIES, plan -> plan.category() == null ? null : plan.category().code(),
                DIFFERENT_BENCHMARKS, plan -> plan.benchmark() == null ? null
                        : plan.benchmark().toLowerCase(Locale.ROOT),
                DIFFERENT_PLANS, plan -> plan.profile().plan(),
                DIFFERENT_OPTIONS, plan -> plan.profile().option());
        details.forEach((warning, detail) -> {
            if (differ(plans, detail)) {
                warnings.add(warning);
            }
            if (plans.size() > 1 && plans.stream().anyMatch(plan -> detail.apply(plan) == null)) {
                warnings.add(UNKNOWN_DETAILS);
            }
        });
        if (differ(funds, fund -> fund.nav() == null ? null : fund.nav().date())) {
            warnings.add(DIFFERENT_NAV_DATES);
        }
        addReturnWarnings(funds, warnings);

        List<ComparedFund> disclosed = funds.stream().filter(fund -> fund.portfolio() != null).toList();
        if (differ(disclosed, fund -> fund.portfolio().asOf())) {
            warnings.add(DIFFERENT_PORTFOLIO_DATES);
        }
        if (differ(disclosed.stream().filter(fund -> !fund.portfolio().figures().industries().isEmpty()).toList(),
                fund -> fund.plan().amcCode())) {
            warnings.add(DIFFERENT_INDUSTRY_NAMES);
        }
        if (plans.stream().map(plan -> plan.profile().schemeId()).distinct().count() < plans.size()) {
            warnings.add(SAME_FUND);
        }
        return warnings;
    }

    private static void addReturnWarnings(List<ComparedFund> funds, Set<ComparisonWarning> warnings) {
        Map<String, List<Result>> byPeriod = funds.stream()
                .filter(fund -> fund.returns() != null)
                .flatMap(fund -> fund.returns().periods().stream())
                .collect(Collectors.groupingBy(Result::period));
        for (List<Result> results : byPeriod.values()) {
            if (differ(results, Result::start) || differ(results, Result::end)) {
                warnings.add(DIFFERENT_RETURN_DATES);
            }
            if (results.stream().anyMatch(result -> result.unavailable() == null)
                    && results.stream().anyMatch(result -> result.unavailable() == Unavailable.NOT_ENOUGH_HISTORY)) {
                warnings.add(DIFFERENT_HISTORY);
            }
        }
    }

    /** Only known values are compared. */
    private static <T> boolean differ(List<T> items, Function<? super T, ?> value) {
        return items.stream().map(value).filter(Objects::nonNull).distinct().limit(2).count() > 1;
    }
}
