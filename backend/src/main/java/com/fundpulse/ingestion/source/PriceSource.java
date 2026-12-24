package com.fundpulse.ingestion.source;

/** A provider of stock prices. Implementations only fetch and parse. They never touch the database. */
public interface PriceSource {

    /** Matches data_provider.code. */
    String providerCode();

    /** Connects to the provider. The caller must close the session. */
    PriceSession open();
}
