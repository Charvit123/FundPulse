package com.fundpulse.sourcing.api;

import java.util.List;
import java.util.Optional;

public interface DataProviders {

    /** The configured stock price provider, or empty when prices are switched off. */
    Optional<DataProvider> activePriceProvider();

    /** Every source whose data may be shown to the public today. Invented data is left out in production. */
    List<DataProvider> displayable();
}
