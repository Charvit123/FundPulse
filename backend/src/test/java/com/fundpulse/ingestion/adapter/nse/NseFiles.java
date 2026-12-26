package com.fundpulse.ingestion.adapter.nse;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.zip.GZIPOutputStream;

/**
 * Builds invented files in the layout of NSE's Snapshot 15 CM document, v1.31. Fields are written one after
 * another, so a wrong offset in the parser shows up as a wrong value. No NSE data is used.
 */
public final class NseFiles {

    private static final LocalDateTime EPOCH = LocalDateTime.of(1980, 1, 1, 0, 0);

    private NseFiles() {
    }

    /** @param at time in IST */
    public static byte[] price(int token, String at, int pricePaise, long volume) {
        ByteBuffer record = record(104, 5, at);
        record.putInt(token).putInt(pricePaise)
                .putLong(1001).putInt(1002)
                .putLong(1003).putInt(1004)
                .putLong(volume).putInt(1005)
                .putInt(1006).putInt(1007).putInt(1008).putInt(1009)
                .putInt(1010).putInt(1011).putInt(1012).putInt(1013)
                .putLong(1014).putInt(1015).putLong(-1016);
        return complete(record);
    }

    public static byte[] security(int token, String symbol, String series, String name) {
        ByteBuffer record = record(141, 7, "2026-12-23T18:00");
        record.putInt(token).put(padded(symbol, 10)).put(padded(series, 2))
                .putDouble(5_000_000).putShort((short) 1).putShort((short) 41)
                .put(padded("", 12)).putShort((short) 0)
                .putInt(0).putInt(0).putInt(0).putInt(1).putInt(5)
                .put(padded(name, 25))
                .putInt(0).putInt(0).putInt(0).putInt(0).putInt(0).putInt(0)
                .putShort((short) 1).putShort((short) 0)
                .put(new byte[18]);
        return complete(record);
    }

    /** One line of the end-of-day file: high, low, open, close and previous close as text. */
    public static byte[] daily(String symbol, String series, String high, String low, String open, String close,
            String previousClose, long volume) {
        String line = "%-10s%-2s%10s%10s%10s%10s%10s%12d%25s\r\n".formatted(
                symbol, series, high, low, open, close, previousClose, volume, "1.00");
        if (line.length() != 101) {
            throw new IllegalStateException(line.length() + " bytes");
        }
        return line.getBytes(StandardCharsets.US_ASCII);
    }

    public static byte[] file(byte[]... records) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List.of(records).forEach(out::writeBytes);
        return out.toByteArray();
    }

    public static byte[] gzip(byte[] content) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
            gzip.write(content);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    private static ByteBuffer record(int bytes, int transcode, String at) {
        long seconds = ChronoUnit.SECONDS.between(EPOCH, LocalDateTime.parse(at));
        return ByteBuffer.allocate(bytes).order(ByteOrder.LITTLE_ENDIAN)
                .putShort((short) transcode).putInt((int) seconds).putShort((short) bytes);
    }

    private static byte[] complete(ByteBuffer record) {
        if (record.hasRemaining()) {
            throw new IllegalStateException(record.remaining() + " bytes missing");
        }
        return record.array();
    }

    private static byte[] padded(String text, int length) {
        return java.util.Arrays.copyOf(
                String.format("%-" + length + "s", text).getBytes(StandardCharsets.US_ASCII), length);
    }
}
