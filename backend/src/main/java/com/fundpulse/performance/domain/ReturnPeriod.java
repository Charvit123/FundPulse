package com.fundpulse.performance.domain;

import java.time.LocalDate;
import java.time.Period;

/** The periods of docs/FINANCIAL_CALCULATIONS.md section 3. */
public enum ReturnPeriod {
    ONE_DAY("1D", Period.ofDays(1)),
    ONE_WEEK("1W", Period.ofDays(7)),
    ONE_MONTH("1M", Period.ofMonths(1)),
    THREE_MONTHS("3M", Period.ofMonths(3)),
    SIX_MONTHS("6M", Period.ofMonths(6)),
    ONE_YEAR("1Y", Period.ofYears(1)),
    THREE_YEARS("3Y", Period.ofYears(3)),
    FIVE_YEARS("5Y", Period.ofYears(5)),
    TEN_YEARS("10Y", Period.ofYears(10)),
    /** From the first NAV that FundPulse has, which can be much later than the fund's launch. */
    SINCE_FIRST_NAV("SINCE_FIRST_NAV", null);

    private final String code;
    private final Period length;

    ReturnPeriod(String code, Period length) {
        this.code = code;
        this.length = length;
    }

    public String code() {
        return code;
    }

    /** The day on which the period should start. A month without that day gives its last day. */
    LocalDate startFor(LocalDate end, LocalDate firstNavDate) {
        return length == null ? firstNavDate : end.minus(length);
    }

    /** Only periods longer than one year are annualised. */
    boolean isAnnualised(LocalDate end, LocalDate firstNavDate) {
        return startFor(end, firstNavDate).isBefore(end.minusYears(1));
    }
}
