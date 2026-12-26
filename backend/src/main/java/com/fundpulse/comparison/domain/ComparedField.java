package com.fundpulse.comparison.domain;

/** The parts of a comparison that a caller can ask for. The description of each fund is always given. */
public enum ComparedField {
    OFFICIAL_NAV,
    RETURNS,
    /** Standard deviation and maximum drawdown, from official NAVs only. */
    RISK,
    /** Top holdings, industries and concentration. */
    PORTFOLIO,
    OVERLAP;

    /** Figures that readers expect in a comparison, but that FundPulse has no data or method for. */
    public enum Unsupported {
        AUM(Reason.NO_APPROVED_SOURCE),
        EXPENSE_RATIO(Reason.NO_APPROVED_SOURCE),
        BENCHMARK_RETURNS(Reason.INDEX_DATA_NOT_LICENSED),
        /** Alpha, beta and tracking error. */
        BENCHMARK_RISK(Reason.INDEX_DATA_NOT_LICENSED),
        /** Sharpe and Sortino ratio. */
        RISK_ADJUSTED_RETURN(Reason.NO_APPROVED_SOURCE);

        private final Reason reason;

        Unsupported(Reason reason) {
            this.reason = reason;
        }

        public Reason reason() {
            return reason;
        }
    }

    public enum Reason {
        NO_APPROVED_SOURCE, INDEX_DATA_NOT_LICENSED
    }
}
