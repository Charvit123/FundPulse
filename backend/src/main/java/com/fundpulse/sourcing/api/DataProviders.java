package com.fundpulse.sourcing.api;

import java.util.List;
import java.util.Optional;

public interface DataProviders {

    /** The configured stock price provider, or empty when prices are switched off. */
    Optional<DataProvider> activePriceProvider();

    /** The configured source of official NAVs, or empty when NAV ingestion is switched off. */
    Optional<DataProvider> activeNavProvider();

    /** Every source whose data may be shown to the public today. Invented data is left out in production. */
    List<DataProvider> displayable();
}
