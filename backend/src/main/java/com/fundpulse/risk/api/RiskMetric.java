package com.fundpulse.risk.api;

/** The metrics of RISK-1 in docs/FINANCIAL_CALCULATIONS.md, in the order in which they are shown. */
public enum RiskMetric {
    /** Percent per year. */
    STANDARD_DEVIATION(Unit.PERCENT, false, false, false),
    /** Percent, zero or below. From every published NAV, not only the weekly ones. */
    MAXIMUM_DRAWDOWN(Unit.PERCENT, false, false, false),
    SHARPE_RATIO(Unit.RATIO, false, true, true),
    SORTINO_RATIO(Unit.RATIO, false, true, true),
    /** Percentage points per year. */
    ALPHA(Unit.PERCENT, true, true, true),
    BETA(Unit.RATIO, true, false, false),
    /** Percent per year. */
    TRACKING_ERROR(Unit.PERCENT, true, false, false);

    public enum Unit {
        PERCENT, RATIO
    }

    private final Unit unit;
    private final boolean needsBenchmark;
    private final boolean needsRiskFreeRate;
    private final boolean needsThreeYears;

    RiskMetric(Unit unit, boolean needsBenchmark, boolean needsRiskFreeRate, boolean needsThreeYears) {
        this.unit = unit;
        this.needsBenchmark = needsBenchmark;
        this.needsRiskFreeRate = needsRiskFreeRate;
        this.needsThreeYears = needsThreeYears;
    }

    public Unit unit() {
        return unit;
    }

    public boolean needsBenchmark() {
        return needsBenchmark;
    }

    public boolean needsRiskFreeRate() {
        return needsRiskFreeRate;
    }

    /** An average return over a shorter time is mostly chance, so nothing is built on it. */
    public boolean needsThreeYears() {
        return needsThreeYears;
    }
}
