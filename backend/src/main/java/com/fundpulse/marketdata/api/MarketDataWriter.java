package com.fundpulse.marketdata.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** How ingestion stores securities and prices. */
public interface MarketDataWriter {

    void saveSecurities(String providerCode, List<SecurityRecord> securities);

    /**
     * Stores the usable prices and returns the others. Saving the same batch again changes nothing.
     *
     * @param tradeDate every price must belong to this date in IST
     */
    List<RejectedPrice> savePrices(
            String providerCode, LocalDate tradeDate, List<PriceRecord> prices, long ingestionRunId, Instant receivedAt);
}
