package com.fundpulse.ingestion.source;

import java.util.Set;

/** A provider of stock prices. Implementations only fetch and parse. They never touch the database. */
public interface PriceSource {

    /** Matches data_provider.code. */
    String providerCode();

    /**
     * Connects to the provider. The caller must close the session.
     *
     * @param isins the shares that funds hold. A provider that is asked about single stocks is asked only about these,
     *              and one that delivers whole files ignores them
     */
    PriceSession open(Set<String> isins);
}
