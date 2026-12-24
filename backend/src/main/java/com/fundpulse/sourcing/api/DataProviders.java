package com.fundpulse.sourcing.api;

import java.util.Optional;

public interface DataProviders {

    /** The configured stock price provider, or empty when prices are switched off. */
    Optional<DataProvider> activePriceProvider();
}
