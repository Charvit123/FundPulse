package com.fundpulse.fund.api;

import java.time.LocalDate;
import java.util.List;

/** How ingestion stores funds. */
public interface FundWriter {

    /**
     * Adds or updates a fund with its fund house, category and plans in one transaction. Saving the same fund again
     * changes nothing except its date.
     *
     * @throws FundConflictException when another source already has the fund or one of its scheme codes
     */
    void save(FundRecord fund, String providerCode, LocalDate asOf, long ingestionRunId);

    /** Every fund from a source, including funds that may not be shown. */
    List<StoredFund> fundsFrom(String providerCode);

    /**
     * @param category in the source's words, such as "Open Ended Schemes(Equity Scheme - Large Cap Fund)", or null
     */
    record FundRecord(String name, String amcName, String category, List<PlanRecord> plans) {
    }

    /** @param plan and option in the source's words, or null, like the ISINs */
    record PlanRecord(String schemeCode, String plan, String option, String isin, String isinReinvestment) {
    }

    /** @param sourceAsOf when the fund was last read from its source */
    record StoredFund(long schemeId, long amcId, String name, LocalDate sourceAsOf, List<StoredPlan> plans) {
    }

    record StoredPlan(long id, String schemeCode) {
    }

    class FundConflictException extends RuntimeException {

        public FundConflictException(String message) {
            super(message);
        }
    }
}
