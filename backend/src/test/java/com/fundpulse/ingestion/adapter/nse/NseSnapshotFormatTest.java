package com.fundpulse.ingestion.adapter.nse;

import static com.fundpulse.ingestion.adapter.nse.NseFiles.daily;
import static com.fundpulse.ingestion.adapter.nse.NseFiles.file;
import static com.fundpulse.ingestion.adapter.nse.NseFiles.gzip;
import static com.fundpulse.ingestion.adapter.nse.NseFiles.price;
import static com.fundpulse.ingestion.adapter.nse.NseFiles.security;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fundpulse.ingestion.source.PriceSourceException;
import com.fundpulse.marketdata.api.DailyPriceRecord;
import com.fundpulse.marketdata.api.PriceRecord;
import com.fundpulse.marketdata.api.SecurityRecord;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class NseSnapshotFormatTest {

    private static final byte[] TWO_PRICES =
            file(price(2885, "2026-12-24T10:45:00", 123_456, 9_000_000_000L), price(11536, "2026-12-24T10:45:01", 5, 0));

    @Test
    void readsPricesInRupeesAndTimesInIst() {
        assertThat(NseSnapshotFormat.prices(gzip(TWO_PRICES), 0)).containsExactly(
                new PriceRecord("2885", Instant.parse("2026-12-24T05:15:00Z"), new BigDecimal("1234.56"), null,
                        9_000_000_000L),
                new PriceRecord("11536", Instant.parse("2026-12-24T05:15:01Z"), new BigDecimal("0.05"), null, 0L));
    }

    @Test
    void readsSecuritiesAndSkipsTestSymbols() {
        byte[] content = file(security(2885, "ABC", "EQ", "ABC LIMITED"), security(9, "001NSETEST", "EQ", "TEST"));

        assertThat(NseSnapshotFormat.securities(content, 0))
                .containsExactly(new SecurityRecord("2885", "ABC", "EQ", "ABC LIMITED", null));
    }

    @Test
    void skipsATrailerOfTheConfiguredSize() {
        byte[] trailer = new byte[4];
        byte[] content = file(price(1, "2026-12-24T10:45", 100, 1), trailer, price(2, "2026-12-24T10:45", 200, 1),
                trailer);

        assertThat(NseSnapshotFormat.prices(gzip(content), 4)).extracting(PriceRecord::token).containsExactly("1", "2");
        assertThatThrownBy(() -> NseSnapshotFormat.prices(gzip(content), 0)).isInstanceOf(PriceSourceException.class);
    }

    @Test
    void readsEndOfDayPricesFromFixedColumns() {
        byte[] content = file(daily("ABC", "EQ", "105.50", "99.10", "100.00", "104.25", "99.95", 1234),
                daily("M&M-X", "BE", "0.00", "0.00", "0.00", "7.05", "0.00", 0),
                daily("001NSETEST", "EQ", "1.00", "1.00", "1.00", "1.00", "1.00", 1));

        assertThat(NseSnapshotFormat.dailyPrices(content)).containsExactly(
                new DailyPriceRecord("ABC", "EQ", new BigDecimal("100.00"), new BigDecimal("105.50"),
                        new BigDecimal("99.10"), new BigDecimal("104.25"), new BigDecimal("99.95"), 1234L),
                new DailyPriceRecord("M&M-X", "BE", null, null, null, new BigDecimal("7.05"), null, 0L));
    }

    @Test
    void refusesEndOfDayFilesThatAreIncompleteOrUnclear() {
        byte[] line = daily("ABC", "EQ", "105.50", "99.10", "100.00", "104.25", "99.95", 1234);
        byte[] shifted = file(line, line);
        shifted[100] = 'X';

        assertThatThrownBy(() -> NseSnapshotFormat.dailyPrices(new byte[0])).hasMessageContaining("0 bytes");
        assertThatThrownBy(() -> NseSnapshotFormat.dailyPrices(Arrays.copyOf(line, 60)))
                .hasMessageContaining("multiple of 101");
        assertThatThrownBy(() -> NseSnapshotFormat.dailyPrices(shifted)).hasMessageContaining("line break");
        // Paise would look like this. Taking them for rupees would make every price 100 times too high.
        assertThatThrownBy(() -> NseSnapshotFormat.dailyPrices(
                daily("ABC", "EQ", "10550", "9910", "10000", "10425", "9995", 1234)))
                .isInstanceOf(PriceSourceException.class).hasMessageContaining("unit is not clear");
    }

    @Test
    void acceptsAnEmptyFile() {
        assertThat(NseSnapshotFormat.prices(gzip(new byte[0]), 0)).isEmpty();
    }

    @Test
    void refusesIncompleteOrChangedFiles() {
        byte[] compressed = gzip(TWO_PRICES);
        byte[] cutDownload = Arrays.copyOf(compressed, compressed.length - 10);
        byte[] cutRecord = gzip(Arrays.copyOf(TWO_PRICES, 150));
        byte[] otherLength = TWO_PRICES.clone();
        otherLength[104 + 6] = 96;

        assertThatThrownBy(() -> NseSnapshotFormat.prices(cutDownload, 0)).hasMessageContaining("complete gzip");
        assertThatThrownBy(() -> NseSnapshotFormat.prices(TWO_PRICES, 0)).hasMessageContaining("complete gzip");
        assertThatThrownBy(() -> NseSnapshotFormat.prices(cutRecord, 0)).hasMessageContaining("multiple of 104");
        assertThatThrownBy(() -> NseSnapshotFormat.prices(gzip(otherLength), 0)).hasMessageContaining("byte 104");
    }
}
