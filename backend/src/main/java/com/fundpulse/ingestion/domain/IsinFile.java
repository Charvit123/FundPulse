package com.fundpulse.ingestion.domain;

import com.fundpulse.ingestion.api.IsinUpload.Reason;
import com.fundpulse.ingestion.api.IsinUpload.Rejection;
import com.fundpulse.marketdata.api.IsinRecord;
import com.fundpulse.shared.api.Isin;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Reads FundPulse's own CSV format: a header line "symbol,series,isin" and one line for each stock.
 *
 * @param records each symbol and series once
 */
record IsinFile(List<IsinRecord> records, List<Rejection> rejections) {

    private static final String HEADER = "symbol,series,isin";
    private static final Pattern SYMBOL = Pattern.compile("[A-Z0-9&-]{1,20}");
    private static final Pattern SERIES = Pattern.compile("[A-Z0-9]{1,2}");

    /** @throws IllegalArgumentException when it is another kind of file. The message is for operators */
    static IsinFile read(byte[] content) {
        String text = new String(content, StandardCharsets.UTF_8);
        List<String> lines = (text.startsWith("\uFEFF") ? text.substring(1) : text).lines().toList();
        if (lines.isEmpty() || !lines.getFirst().strip().equalsIgnoreCase(HEADER)) {
            throw new IllegalArgumentException("The first line must be \"" + HEADER + "\".");
        }
        Map<Integer, IsinRecord> rows = new LinkedHashMap<>();
        List<Rejection> rejections = new ArrayList<>();
        for (int index = 1; index < lines.size(); index++) {
            if (lines.get(index).isBlank()) {
                continue;
            }
            String[] fields = lines.get(index).split(",", -1);
            Reason problem = problemWith(fields);
            if (problem == null) {
                rows.put(index + 1, new IsinRecord(fields[0].strip(), fields[1].strip(), Isin.valid(fields[2])));
            } else {
                rejections.add(new Rejection(index + 1, problem));
            }
        }

        Map<String, Set<String>> isinsOfStock = new HashMap<>();
        Map<String, Set<String>> symbolsOfIsin = new HashMap<>();
        rows.values().forEach(row -> {
            isinsOfStock.computeIfAbsent(stock(row), key -> new TreeSet<>()).add(row.isin());
            symbolsOfIsin.computeIfAbsent(row.isin(), key -> new TreeSet<>()).add(row.symbol());
        });
        Map<String, IsinRecord> usable = new LinkedHashMap<>();
        rows.forEach((line, row) -> {
            if (isinsOfStock.get(stock(row)).size() > 1 || symbolsOfIsin.get(row.isin()).size() > 1) {
                rejections.add(new Rejection(line, Reason.CONFLICTING_ROWS));
            } else {
                usable.put(stock(row), row);
            }
        });
        rejections.sort(Comparator.comparingInt(Rejection::line));
        return new IsinFile(List.copyOf(usable.values()), rejections);
    }

    private static Reason problemWith(String[] fields) {
        if (fields.length != 3) {
            return Reason.MALFORMED_ROW;
        }
        if (!SYMBOL.matcher(fields[0].strip()).matches() || !SERIES.matcher(fields[1].strip()).matches()) {
            return Reason.INVALID_SYMBOL;
        }
        return Isin.valid(fields[2]) == null ? Reason.INVALID_ISIN : null;
    }

    private static String stock(IsinRecord row) {
        return row.symbol() + "/" + row.series();
    }
}
