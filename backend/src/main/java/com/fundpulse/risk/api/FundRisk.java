package com.fundpulse.risk.api;

import com.fundpulse.fund.api.PlanProfile;
import com.fundpulse.performance.api.Unavailable;
import com.fundpulse.sourcing.api.DataProvider;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/** Risk metrics of several plans over the same weeks, following docs/FINANCIAL_CALCULATIONS.md. */
public interface FundRisk {

    /** The version of the method behind every figure. */
    String METHODOLOGY = "RISK-1";

    /**
     * In the order of the codes.
     *
     * @throws com.fundpulse.shared.api.ResourceNotFoundException for a code that is unknown or may not be shown
     */
    ComparedRisk compare(List<String> schemeCodes, Collection<RiskPeriod> periods);

    /** @param riskFreeName the series in use, or null when there is none */
    record ComparedRisk(List<PlanRisk> plans, String riskFreeName, List<DataProvider> sources) {
    }

    /**
     * @param firstNavDate null when no NAV is available
     * @param benchmark    the stated one, or null when it is unknown
     * @param unavailable  why the plan has no metrics at all, or null
     */
    record PlanRisk(PlanProfile plan, LocalDate firstNavDate, String benchmark, boolean hasBenchmarkLevels,
            Unavailable unavailable, List<PeriodRisk> periods) {
    }

    /**
     * @param start       Friday of the first week. The NAV of that week is the one that the first return starts from
     * @param end         Friday of the last whole week
     * @param largeChange whether a NAV within the period was more than 20% away from the one before it
     * @param metrics     one for each {@link RiskMetric}
     * @param drawdown    null when the maximum drawdown is not available
     */
    record PeriodRisk(RiskPeriod period, LocalDate start, LocalDate end, boolean largeChange,
            List<MetricValue> metrics, Drawdown drawdown) {

        public MetricValue metric(RiskMetric metric) {
            return metrics.get(metric.ordinal());
        }
    }

    /**
     * @param value        with 4 decimals, in percent or as a ratio, or null when unavailable says why
     * @param observations weekly returns that were used, or NAVs for the maximum drawdown
     */
    record MetricValue(RiskMetric metric, BigDecimal value, int observations, NoMetric unavailable) {
    }

    /**
     * The largest fall from a peak to a later low.
     *
     * @param percent   zero or below. The dates are null when the NAV never fell
     * @param recovered first day on which the NAV was back at the peak, or null when that did not happen in the period
     */
    record Drawdown(BigDecimal percent, LocalDate peak, LocalDate low, LocalDate recovered) {
    }

    /** Why a metric is not shown. */
    enum NoMetric {
        /** No source has stated the fund's benchmark. */
        BENCHMARK_UNKNOWN,
        /** No total return levels of the benchmark may be used. */
        BENCHMARK_DATA_MISSING,
        /** No risk-free rate may be used. */
        RISK_FREE_RATE_MISSING,
        /** The metric needs three years. */
        PERIOD_TOO_SHORT,
        /** The first NAV is later than the start of the period. */
        NOT_ENOUGH_HISTORY,
        /** Fewer than 90% of the weekly returns can be calculated with every series that the metric needs. */
        TOO_MANY_GAPS,
        /** The formula would divide by zero. */
        NOT_DEFINED
    }
}
