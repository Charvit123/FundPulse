package com.fundpulse.sourcing.api;

import java.time.Duration;
import java.time.LocalDate;
import java.util.Set;

/**
 * An external or synthetic data source and what FundPulse may do with its data.
 *
 * @param declaredDelay how old the provider says its data is when published, or null when that does not apply.
 *                      Every price provider has one
 * @param rights        rights confirmed by a reviewer; anything absent is not allowed
 * @param rightsEndOn   last day on which the rights apply, or null if open-ended
 */
public record DataProvider(
        String code,
        String name,
        boolean synthetic,
        Duration declaredDelay,
        Set<UsageRight> rights,
        LocalDate rightsEndOn,
        String attribution) {

    public boolean allows(UsageRight right, LocalDate on) {
        return rights.contains(right) && (rightsEndOn == null || !on.isAfter(rightsEndOn));
    }
}
