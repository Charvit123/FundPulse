package com.fundpulse.ingestion.adapter.nse;

import static com.fundpulse.ingestion.adapter.nse.NseFiles.file;
import static com.fundpulse.ingestion.adapter.nse.NseFiles.gzip;
import static com.fundpulse.ingestion.adapter.nse.NseFiles.price;
import static com.fundpulse.ingestion.adapter.nse.NseFiles.security;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fundpulse.ingestion.source.PriceSourceException;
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
