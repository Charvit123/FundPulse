package com.fundpulse.ingestion.source;

import com.fundpulse.marketdata.api.CorporateActionRecord;
import com.fundpulse.marketdata.api.DailyPriceRecord;
import com.fundpulse.marketdata.api.PriceRecord;
import com.fundpulse.marketdata.api.SecurityRecord;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PriceSession extends AutoCloseable {

    /** The latest list of securities published on or before the date. */
    SecurityList securities(LocalDate date);

    /**
     * Price files available for a trading date, oldest first.
     *
     * @param now the time of the request, so that nothing newer than the provider's delay is returned
     */
    List<String> priceFiles(LocalDate tradeDate, Instant now);

    /** @throws PriceConnectionException when the session cannot be used any more */
    PriceFile read(LocalDate tradeDate, String fileName);

    /** The official end-of-day prices of a trading date, or empty when the provider has no file for it. */
    Optional<DailyFile> dailyPrices(LocalDate tradeDate);

    /**
     * All known splits, dividends and similar events of the listed stocks, or empty when the provider does not list
     * them. A stock whose events cannot be read is in the list as unreadable.
     */
    default Optional<List<CorporateActionRecord>> corporateActions() {
        return Optional.empty();
    }

    @Override
    void close();

    record SecurityList(LocalDate publishedOn, List<SecurityRecord> securities) {
    }

    /** @param sha256 checksum of the file as received, or null when there is no real file */
    record DailyFile(String name, String sha256, List<DailyPriceRecord> prices) {
    }

    /** @param sha256 checksum of the file as received, or null when there is no real file */
    record PriceFile(String sha256, List<PriceRecord> prices) {
    }
}
