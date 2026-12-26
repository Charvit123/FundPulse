package com.fundpulse.ingestion.adapter.nse;

import com.fundpulse.ingestion.source.PriceSourceException;
import com.fundpulse.marketdata.api.DailyPriceRecord;
import com.fundpulse.marketdata.api.PriceRecord;
import com.fundpulse.marketdata.api.SecurityRecord;
import com.fundpulse.shared.api.MarketTime;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/**
 * Reads the binary files described in NSE's "Snapshot 15 CM" document, version 1.31. Numbers are little-endian
 * and packed, prices are in paise, and times count seconds from 1 January 1980.
 *
 * <p>The document does not name the time zone of those times. They are read as IST.
 */
final class NseSnapshotFormat {

    static final int HEADER_BYTES = 8;
    static final int PRICE_RECORD_BYTES = HEADER_BYTES + 96;
    static final int SECURITY_RECORD_BYTES = HEADER_BYTES + 133;

    /** Far above a full market file, and low enough to stop a damaged file from filling memory. */
    static final int MAX_UNCOMPRESSED_BYTES = 32 * 1024 * 1024;

    static final int DAILY_RECORD_BYTES = 101;
    private static final Pattern DAILY_PRICE = Pattern.compile("\\d{1,8}\\.\\d{1,4}");

    private static final LocalDateTime EPOCH = LocalDateTime.of(1980, 1, 1, 0, 0);
    private static final int PAISE_SCALE = 2;
    private static final String TEST_SYMBOL_SUFFIX = "NSETEST";

    private NseSnapshotFormat() {
    }

    static List<PriceRecord> prices(byte[] gzip, int trailerBytes) {
        List<PriceRecord> prices = new ArrayList<>();
        forEachRecord(unzip(gzip), PRICE_RECORD_BYTES, trailerBytes, (time, data) -> {
            String token = Integer.toUnsignedString(data.getInt(0));
            BigDecimal lastPrice = BigDecimal.valueOf(data.getInt(4), PAISE_SCALE);
            long volume = data.getLong(32);
            // "Close Price" is not used: the document does not say whether it is today's or the previous close.
            prices.add(new PriceRecord(token, time, lastPrice, null, volume));
        });
        return prices;
    }

    static List<SecurityRecord> securities(byte[] file, int trailerBytes) {
        List<SecurityRecord> securities = new ArrayList<>();
        forEachRecord(file, SECURITY_RECORD_BYTES, trailerBytes, (time, data) -> {
            String symbol = text(data, 4, 10);
            if (!symbol.isEmpty() && !symbol.endsWith(TEST_SYMBOL_SUFFIX)) {
                securities.add(new SecurityRecord(
                        Integer.toUnsignedString(data.getInt(0)), symbol, text(data, 14, 2), text(data, 62, 25), null));
            }
        });
        return securities;
    }

    /**
     * End-of-day prices from "CMBhavcopy_DDMMYYYY.txt": fixed-width text, 101 bytes for each stock. The document does
     * not say whether these prices are in rupees or paise, so a price without a decimal point is refused.
     */
    static List<DailyPriceRecord> dailyPrices(byte[] file) {
        if (file.length == 0 || file.length % DAILY_RECORD_BYTES != 0) {
            throw new PriceSourceException("NSE end-of-day file has " + file.length
                    + " bytes, which is not a multiple of " + DAILY_RECORD_BYTES + ". It is incomplete, or its format has changed.");
        }
        String text = new String(file, StandardCharsets.US_ASCII);
        List<DailyPriceRecord> prices = new ArrayList<>();
        for (int start = 0; start < text.length(); start += DAILY_RECORD_BYTES) {
            String row = text.substring(start, start + DAILY_RECORD_BYTES);
            if (!row.endsWith("\r\n")) {
                throw new PriceSourceException("NSE end-of-day record at byte " + start
                        + " does not end with a line break. The format has changed.");
            }
            String symbol = row.substring(0, 10).strip();
            if (!symbol.endsWith(TEST_SYMBOL_SUFFIX)) {
                prices.add(new DailyPriceRecord(symbol, row.substring(10, 12).strip(),
                        positive(dailyPrice(row, 32)), positive(dailyPrice(row, 12)), positive(dailyPrice(row, 22)),
                        dailyPrice(row, 42), positive(dailyPrice(row, 52)), quantity(row.substring(62, 74).strip())));
            }
        }
        return prices;
    }

    private static BigDecimal dailyPrice(String row, int offset) {
        String text = row.substring(offset, offset + 10).strip();
        if (!DAILY_PRICE.matcher(text).matches()) {
            throw new PriceSourceException("NSE end-of-day price \"" + text
                    + "\" is not a number with a decimal point, so its unit is not clear.");
        }
        return new BigDecimal(text);
    }

    private static BigDecimal positive(BigDecimal price) {
        return price.signum() > 0 ? price : null;
    }

    private static Long quantity(String text) {
        if (!text.matches("\\d{1,12}")) {
            throw new PriceSourceException("NSE end-of-day quantity \"" + text + "\" is not a whole number.");
        }
        return Long.valueOf(text);
    }

    /** Refuses the whole file if any record has the wrong length, because every later price would be garbage. */
    private static void forEachRecord(
            byte[] file, int recordBytes, int trailerBytes, BiConsumer<Instant, ByteBuffer> reader) {
        int step = recordBytes + trailerBytes;
        if (file.length % step != 0) {
            throw new PriceSourceException("NSE file has " + file.length + " bytes, which is not a multiple of "
                    + step + ". It is incomplete, or its format has changed.");
        }
        ByteBuffer buffer = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
        for (int start = 0; start < file.length; start += step) {
            int statedBytes = Short.toUnsignedInt(buffer.getShort(start + 6));
            if (statedBytes != recordBytes) {
                throw new PriceSourceException("NSE record at byte " + start + " says it has " + statedBytes
                        + " bytes instead of " + recordBytes + ". The format has changed.");
            }
            long seconds = Integer.toUnsignedLong(buffer.getInt(start + 2));
            Instant time = EPOCH.plusSeconds(seconds).atZone(MarketTime.IST).toInstant();
            ByteBuffer data = buffer.slice(start + HEADER_BYTES, recordBytes - HEADER_BYTES)
                    .order(ByteOrder.LITTLE_ENDIAN);
            reader.accept(time, data);
        }
    }

    private static byte[] unzip(byte[] gzip) {
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(gzip))) {
            byte[] content = in.readNBytes(MAX_UNCOMPRESSED_BYTES + 1);
            if (content.length > MAX_UNCOMPRESSED_BYTES) {
                throw new PriceSourceException("NSE file is larger than " + MAX_UNCOMPRESSED_BYTES + " bytes.");
            }
            return content;
        } catch (IOException e) {
            throw new PriceSourceException("NSE file is not a complete gzip file.", e);
        }
    }

    private static String text(ByteBuffer data, int offset, int length) {
        byte[] bytes = new byte[length];
        data.get(offset, bytes);
        String text = new String(bytes, StandardCharsets.US_ASCII);
        int end = text.indexOf('\0');
        return (end < 0 ? text : text.substring(0, end)).strip();
    }
}
