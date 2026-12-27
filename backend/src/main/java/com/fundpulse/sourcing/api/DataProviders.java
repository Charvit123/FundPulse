package com.fundpulse.sourcing.api;

import java.util.List;
import java.util.Optional;

public interface DataProviders {

    /** The configured stock price provider, or empty when prices are switched off. */
    Optional<DataProvider> activePriceProvider();

    /** The configured source of official NAVs, or empty when NAV ingestion is switched off. */
    Optional<DataProvider> activeNavProvider();

    /** The configured source of fund details, NAVs and portfolios together, or empty when it is switched off. */
    Optional<DataProvider> activeFundDataProvider();

    /** Any source by its code, whether or not its data may be used. */
    Optional<DataProvider> find(String code);

    /** Every source whose data may be shown to the public today. Invented data is left out in production. */
    List<DataProvider> displayable();
}
