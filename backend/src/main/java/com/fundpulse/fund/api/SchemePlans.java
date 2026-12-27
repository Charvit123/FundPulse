package com.fundpulse.fund.api;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Finds the plan that a scheme code stands for. */
public interface SchemePlans {

    /** Every known plan by scheme code, including plans that may not be shown. For ingestion only. */
    Map<String, PlanIdentity> byCode();

    /** The names of a fund house's schemes by scheme ID, including schemes that may not be shown. For ingestion only. */
    Map<Long, String> schemeNames(long amcId);

    /** The plan's ID, or empty when the code is unknown or its fund may not be shown. */
    Optional<Long> findVisible(String schemeCode);

    /** By scheme code. Codes that are unknown, or whose fund may not be shown, are left out. */
    Map<String, PlanProfile> findVisible(Collection<String> schemeCodes);

    /** Every Growth plan of those funds that may be shown, also of funds that have ended. */
    List<PlanProfile> growthPlans(Collection<String> categoryCodes);

    /** Every fund of the categories that may be shown, whatever its structure or status. */
    List<SchemeProfile> inCategories(Collection<String> categoryCodes);

    /** Codes of the categories that a source puts under "Equity Scheme", which is SEBI's name for that group. */
    Set<String> equityCategories();

    /** Everything that is not known to have ended, including funds that may not be shown. For operators only. */
    Running running();

    record Running(Set<Long> schemeIds, Set<Long> planIds) {
    }
}
