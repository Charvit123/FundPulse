package com.fundpulse.fund.api;

import java.util.Map;
import java.util.Optional;

/** Finds the plan that a scheme code stands for. */
public interface SchemePlans {

    /** Every known plan by scheme code, including plans that may not be shown. For ingestion only. */
    Map<String, PlanIdentity> byCode();

    /** The plan's ID, or empty when the code is unknown or its fund may not be shown. */
    Optional<Long> findVisible(String schemeCode);
}
