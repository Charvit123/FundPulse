package com.fundpulse.reconciliation.domain;

import java.time.LocalDate;

/** How far back results count, in calendar months up to today. */
public enum AccuracyPeriod {
    ONE_MONTH("1M", 1), THREE_MONTHS("3M", 3), SIX_MONTHS("6M", 6), ONE_YEAR("1Y", 12);

    private final String code;
    private final int months;

    AccuracyPeriod(String code, int months) {
        this.code = code;
        this.months = months;
    }

    public String code() {
        return code;
    }

    LocalDate start(LocalDate today) {
        return today.minusMonths(months);
    }
}
