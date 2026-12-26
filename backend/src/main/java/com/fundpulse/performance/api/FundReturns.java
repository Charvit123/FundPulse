package com.fundpulse.performance.api;

import com.fundpulse.sourcing.api.DataProvider;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Period;
import java.util.List;

/** Returns of several plans over the same dates, following docs/FINANCIAL_CALCULATIONS.md. */
public interface FundReturns {

    /** The version of the method behind every figure. */
    String METHODOLOGY = "PERF-1";

    /**
     * In the order of the codes.
     *
     * @throws com.fundpulse.shared.api.ResourceNotFoundException for a code that is unknown or may not be shown
     */
    Compared compare(List<String> schemeCodes);

    /** Growth of 100 from a common start date. Throws like {@link #compare}. */
    ComparedGrowth growth(List<String> schemeCodes, GrowthPeriod period);

    enum GrowthPeriod {
        ONE_YEAR("1Y", Period.ofYears(1)),
        THREE_YEARS("3Y", Period.ofYears(3)),
        FIVE_YEARS("5Y", Period.ofYears(5)),
        /** As far back as every up-to-date plan has NAVs. */
        LONGEST_SHARED("MAX", null);

        private final String code;
        private final Period length;

        GrowthPeriod(String code, Period length) {
            this.code = code;
            this.length = length;
        }

        public String code() {
            return code;
        }

        /** Null for the longest shared period. */
        public Period length() {
            return length;
        }
    }

    /** @param endDate null when no plan has a usable NAV */
    record Compared(LocalDate endDate, List<PlanReturns> plans, List<DataProvider> sources) {
    }

    /**
     * @param firstNavDate null when no NAV is available
     * @param unavailable  why the plan has no returns at all, or null
     */
    record PlanReturns(String schemeCode, LocalDate firstNavDate, Unavailable unavailable, List<Result> periods) {
    }

    /**
     * @param period      such as "3Y"
     * @param start       day of the NAV at the start, or null without a return
     * @param end         null without a return
     * @param percent     over the whole period, or null without a return
     * @param annualised  per year, or null for periods up to one year and without a return
     * @param largeChange whether a NAV within the period was more than 20% away from the one before it
     * @param unavailable null with a return
     */
    record Result(String period, LocalDate start, LocalDate end, BigDecimal percent, BigDecimal annualised,
            boolean largeChange, Unavailable unavailable) {
    }

    /** @param startDate null, like the end date, when no plan has a usable NAV */
    record ComparedGrowth(LocalDate startDate, LocalDate endDate, List<PlanGrowth> plans, List<DataProvider> sources) {
    }

    /** @param points oldest first, starting at 100. Empty when unavailable says why */
    record PlanGrowth(String schemeCode, Unavailable unavailable, boolean largeChange, List<GrowthPoint> points) {
    }

    record GrowthPoint(LocalDate day, BigDecimal value) {
    }
}
