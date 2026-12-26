package com.fundpulse.risk.domain;

import com.fundpulse.risk.api.FundRisk.PeriodRisk;
import com.fundpulse.risk.api.FundRisk.PlanRisk;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** Why the metrics of several plans are not like-for-like. */
public enum RiskWarning {
    DIFFERENT_CATEGORIES,
    DIFFERENT_PLANS,
    /** Alpha, beta and tracking error are shown against different benchmarks. */
    DIFFERENT_BENCHMARKS,
    /** At least one figure includes a NAV more than 20% away from the one before it. */
    LARGE_NAV_CHANGE;

    public static Set<RiskWarning> of(List<PlanRisk> plans) {
        List<PlanRisk> shown = plans.stream().filter(plan -> plan.periods().stream()
                .anyMatch(period -> hasValue(period, false))).toList();
        Set<RiskWarning> warnings = EnumSet.noneOf(RiskWarning.class);
        if (differ(shown, plan -> plan.plan().categoryCode())) {
            warnings.add(DIFFERENT_CATEGORIES);
        }
        if (differ(shown, plan -> plan.plan().plan())) {
            warnings.add(DIFFERENT_PLANS);
        }
        if (differ(shown.stream().filter(plan -> plan.periods().stream()
                .anyMatch(period -> hasValue(period, true))).toList(), PlanRisk::benchmark)) {
            warnings.add(DIFFERENT_BENCHMARKS);
        }
        if (shown.stream().flatMap(plan -> plan.periods().stream()).anyMatch(PeriodRisk::largeChange)) {
            warnings.add(LARGE_NAV_CHANGE);
        }
        return warnings;
    }

    private static boolean hasValue(PeriodRisk period, boolean againstBenchmark) {
        return period.metrics().stream().anyMatch(metric -> metric.value() != null
                && (!againstBenchmark || metric.metric().needsBenchmark()));
    }

    /** An unknown value also differs from a known one. */
    private static boolean differ(List<PlanRisk> plans, Function<PlanRisk, Object> value) {
        return plans.stream().map(value).distinct().limit(2).count() > 1;
    }
}
