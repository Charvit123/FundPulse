package com.fundpulse.fund.api;

import com.fundpulse.shared.api.InvalidInputException;
import com.fundpulse.shared.api.ResourceNotFoundException;
import com.fundpulse.sourcing.api.DataProvider;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Describes plans for display. */
public interface FundCatalog {

    /** By scheme code. Codes that are unknown, or whose fund may not be shown, are left out. */
    Map<String, PlanDescription> describe(Collection<String> schemeCodes);

    /**
     * One plan for each fund that may be shown and has not ended, sorted by fund name: the Direct Growth plan, or else
     * another Growth plan, or else any plan.
     */
    List<PlanDescription> onePlanPerFund();

    /**
     * The plans in the order of the codes. An unknown code is reported, so that the rest of a shared link works.
     *
     * @param field name of the request parameter, for the message about a repeated code
     */
    default Selection select(String field, List<String> schemeCodes) {
        Set<String> seen = new HashSet<>();
        schemeCodes.stream().filter(code -> !seen.add(code)).findFirst().ifPresent(code -> {
            throw new InvalidInputException(field, "must not have " + code + " more than once");
        });
        Map<String, PlanDescription> found = describe(schemeCodes);
        if (found.isEmpty()) {
            throw new ResourceNotFoundException(
                    "No fund with the scheme codes " + String.join(", ", schemeCodes) + " is available.");
        }
        return new Selection(schemeCodes.stream().filter(found::containsKey).map(found::get).toList(),
                schemeCodes.stream().filter(code -> !found.containsKey(code)).toList());
    }

    /** @param unknown codes that do not exist or may not be shown */
    record Selection(List<PlanDescription> plans, List<String> unknown) {

        public List<String> codes() {
            return plans.stream().map(plan -> plan.profile().schemeCode()).toList();
        }
    }

    /**
     * @param category  null when the fund has no known category
     * @param benchmark the stated benchmark, or null when it is unknown or may not be shown
     * @param benchmarkId null like the benchmark
     * @param planText  the source's own words, or null
     * @param ended     whether a source says that the fund was closed or merged into another one
     * @param sources   every source of this description
     */
    record PlanDescription(PlanProfile profile, String name, String amcCode, String amcName, Category category,
            String benchmark, Long benchmarkId, String planText, String optionText, boolean ended, List<DataProvider> sources) {
    }

    /** @param group null when the source gives none */
    record Category(String code, String group, String name) {
    }
}
