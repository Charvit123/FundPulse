package com.fundpulse.marketdata.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/** How ingestion stores securities and prices. */
public interface MarketDataWriter {

    /**
     * Adds and updates securities. A list that is older than the stored one changes nothing. A mapped ISIN follows the
     * symbol, so a security with a new symbol loses its ISIN until the new symbol is mapped.
     *
     * @param listedOn date of the provider's list
     * @return securities whose symbol changed
     */
    List<SymbolChange> saveSecurities(String providerCode, LocalDate listedOn, List<SecurityRecord> securities);

    /**
     * Stores the usable prices and returns the others. Saving the same batch again changes nothing.
     *
     * @param tradeDate every price must belong to this date in IST
     */
    List<RejectedPrice> savePrices(
            String providerCode, LocalDate tradeDate, List<PriceRecord> prices, long ingestionRunId, Instant receivedAt);

    /** Stores the usable end-of-day prices and returns the others. A changed value replaces the earlier one. */
    List<RejectedPrice> saveDailyPrices(String providerCode, LocalDate tradeDate, List<DailyPriceRecord> prices,
            long ingestionRunId, Instant receivedAt);

    /**
     * Adds and updates ISINs for the stocks of a price provider. Stocks that are not in the list keep theirs. An ISIN
     * that belonged to another symbol moves to the new one.
     *
     * @param isins each symbol and series at most once
     * @return how many listed stocks have an ISIN now
     */
    int saveIsins(String priceProvider, String sourceCode, List<IsinRecord> isins, long ingestionRunId, Instant now);

    /**
     * Replaces what a source says about the events of these stocks, and records that its list was read for the days
     * between {@code from} and {@code today}.
     */
    void saveCorporateActions(String sourceCode, Collection<String> isins, List<CorporateActionRecord> actions,
            LocalDate from, LocalDate today);

    /** Records that the events are not known any more. Estimates that need them are then withheld. */
    void withdrawCorporateActions(String sourceCode);

    /** Whether each of these stocks that the provider lists has an end-of-day price for a day. */
    boolean hasDailyPrices(String providerCode, LocalDate tradeDate, Collection<String> isins);

    record SymbolChange(String token, String from, String to) {
    }
}
