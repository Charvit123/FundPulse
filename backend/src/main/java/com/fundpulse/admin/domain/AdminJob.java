package com.fundpulse.admin.domain;

import java.util.Set;

/** The background jobs as operators see them. The names are the codes in the history of each job. */
public enum AdminJob {
    STOCK_PRICES(Start.BUTTON, "STOCK_PRICES", Set.of("tradeDate")),
    DAILY_STOCK_PRICES(Start.BUTTON, "STOCK_PRICES", Set.of("from", "to")),
    OFFICIAL_NAV(Start.BUTTON, "OFFICIAL_NAV", Set.of()),
    /** Fund details, NAVs and portfolios of a few funds from one source. */
    FUND_DATA(Start.BUTTON, null, Set.of()),
    INDICATIVE_NAV(Start.BUTTON, null, Set.of()),
    CLOSING_ESTIMATE(Start.BUTTON, null, Set.of()),
    RECONCILIATION(Start.BUTTON, null, Set.of("from")),
    STOCK_ISINS(Start.UPLOAD, null, Set.of()),
    PORTFOLIO_DISCLOSURE(Start.UPLOAD, null, Set.of());

    private final Start start;
    private final String pausedWith;
    private final Set<String> inputs;

    AdminJob(Start start, String pausedWith, Set<String> inputs) {
        this.start = start;
        this.pausedWith = pausedWith;
        this.inputs = inputs;
    }

    public Start start() {
        return start;
    }

    /** The job whose pause also covers this one, or null when the schedule cannot be paused. */
    public String pausedWith() {
        return pausedWith;
    }

    /** Days that an operator may give. All are optional. */
    public Set<String> inputs() {
        return inputs;
    }

    public enum Start {
        BUTTON,
        /** Starts with the upload of a file. */
        UPLOAD
    }
}
