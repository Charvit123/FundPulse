package com.fundpulse.marketdata.api;

import com.fundpulse.sourcing.api.DataProvider;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Finds the stocks of the configured price provider by ISIN. */
public interface SecurityLookup {

    /** Empty when prices are switched off or the provider's data may not be shown. */
    Optional<Matches> byIsin(Collection<String> isins);

    /** @param symbols the symbols of each ISIN that was found. More than one means that the match is not clear */
    record Matches(DataProvider source, Map<String, Set<String>> symbols) {
    }
}
