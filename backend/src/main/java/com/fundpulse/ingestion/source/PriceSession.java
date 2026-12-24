package com.fundpulse.ingestion.source;

import com.fundpulse.marketdata.api.PriceRecord;
import com.fundpulse.marketdata.api.SecurityRecord;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public interface PriceSession extends AutoCloseable {

    /** The latest list of securities published on or before the date. */
    SecurityList securities(LocalDate date);

    /**
     * Price files available for a trading date, oldest first.
     *
     * @param now the time of the request, so that nothing newer than the provider's delay is returned
     */
    List<String> priceFiles(LocalDate tradeDate, Instant now);

    PriceFile read(LocalDate tradeDate, String fileName);

    @Override
    void close();

    record SecurityList(LocalDate publishedOn, List<SecurityRecord> securities) {
    }

    /** @param sha256 checksum of the file as received */
    record PriceFile(String sha256, List<PriceRecord> prices) {
    }
}
