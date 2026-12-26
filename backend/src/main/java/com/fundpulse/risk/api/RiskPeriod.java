package com.fundpulse.risk.api;

/** Whole weeks, so that every period has the same number of returns for every fund. */
public enum RiskPeriod {
    ONE_YEAR("1Y", 52),
    THREE_YEARS("3Y", 156),
    FIVE_YEARS("5Y", 260);

    private final String code;
    private final int weeks;

    RiskPeriod(String code, int weeks) {
        this.code = code;
        this.weeks = weeks;
    }

    public String code() {
        return code;
    }

    public int weeks() {
        return weeks;
    }
}
