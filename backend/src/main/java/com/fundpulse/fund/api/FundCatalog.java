package com.fundpulse.fund.api;

import com.fundpulse.sourcing.api.DataProvider;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Describes plans for display. */
public interface FundCatalog {

    /** By scheme code. Codes that are unknown, or whose fund may not be shown, are left out. */
    Map<String, PlanDescription> describe(Collection<String> schemeCodes);

    /**
     * @param category  null when the fund has no known category
     * @param benchmark the stated benchmark, or null when it is unknown or may not be shown
     * @param planText  the source's own words, or null
     * @param ended     whether a source says that the fund was closed or merged into another one
     * @param sources   every source of this description
     */
    record PlanDescription(PlanProfile profile, String name, String amcCode, String amcName, Category category,
            String benchmark, String planText, String optionText, boolean ended, List<DataProvider> sources) {
    }

    /** @param group null when the source gives none */
    record Category(String code, String group, String name) {
    }
}
