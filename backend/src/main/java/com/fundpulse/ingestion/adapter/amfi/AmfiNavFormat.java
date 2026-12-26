package com.fundpulse.ingestion.adapter.amfi;

import com.fundpulse.ingestion.source.NavSourceException;
import com.fundpulse.officialnav.api.NavRecord;
import com.fundpulse.officialnav.api.RejectedNav;
import com.fundpulse.officialnav.api.RejectedNav.Reason;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Reads AMFI's NAVAll.txt as seen in December 2026: a header, then rows separated by semicolons. Lines without a
 * semicolon are headings with a category or an AMC.
 */
final class AmfiNavFormat {

    static final String HEADER =
            "Scheme Code;ISIN Div Payout/ ISIN Growth;ISIN Div Reinvestment;Scheme Name;Plan;Option;"
                    + "Net Asset Value;Date";

    private static final int FIELDS = HEADER.split(";").length;
    private static final int CODE = 0;
    private static final int ISIN = 1;
    private static final int ISIN_REINVESTMENT = 2;
    private static final int VALUE = 6;
    private static final int DATE = 7;

    private static final Pattern SCHEME_CODE = Pattern.compile("\\d{1,20}");
    private static final Pattern ISIN_CODE = Pattern.compile("[A-Z]{2}[A-Z0-9]{9}[0-9]");
    /** For example 24-Dec-2026. */
    private static final DateTimeFormatter DATE_FORMAT = new DateTimeFormatterBuilder()
            .parseCaseInsensitive()
            .appendPattern("dd-MMM-uuuu")
            .toFormatter(Locale.ENGLISH)
            .withResolverStyle(ResolverStyle.STRICT);
    private static final int KEY_LENGTH = 60;
    private static final int LINE_LENGTH = 500;

    private AmfiNavFormat() {
    }

    /** Refuses the whole file when the header differs, because every value might then be in another column. */
    static Parsed parse(String text) {
        List<String> lines = text.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
        String header = lines.isEmpty() ? "" : lines.getFirst().replace("\uFEFF", "");
        if (!withoutSpaces(header).equalsIgnoreCase(withoutSpaces(HEADER))) {
            throw new NavSourceException("The NAV file does not start with the expected header. Its format has "
                    + "changed, or it is another page. It starts with: " + shorten(header, KEY_LENGTH));
        }
        List<NavRecord> records = new ArrayList<>();
        List<RejectedNav> malformed = new ArrayList<>();
        lines.stream().skip(1).filter(line -> line.contains(";")).forEach(line -> read(line, records, malformed));
        return new Parsed(records, malformed);
    }

    private static void read(String line, List<NavRecord> records, List<RejectedNav> malformed) {
        String kept = shorten(line, LINE_LENGTH);
        String[] fields = Stream.of(line.split(";", -1)).map(String::strip).toArray(String[]::new);
        boolean hasCode = SCHEME_CODE.matcher(fields[CODE]).matches();
        String key = hasCode ? fields[CODE] : shorten(line, KEY_LENGTH);
        if (!hasCode || fields.length != FIELDS) {
            malformed.add(new RejectedNav(key, Reason.MALFORMED_ROW, kept));
            return;
        }
        try {
            LocalDate date = LocalDate.parse(fields[DATE], DATE_FORMAT);
            // AMFI writes "-" for a missing ISIN.
            Set<String> isins = Stream.of(fields[ISIN], fields[ISIN_REINVESTMENT])
                    .filter(isin -> ISIN_CODE.matcher(isin).matches())
                    .collect(Collectors.toSet());
            records.add(new NavRecord(fields[CODE], isins, fields[VALUE], date, kept));
        } catch (DateTimeParseException e) {
            malformed.add(new RejectedNav(key, Reason.INVALID_DATE, kept));
        }
    }

    private static String withoutSpaces(String text) {
        return text.replaceAll("\\s", "");
    }

    /** Also drops NUL, which PostgreSQL cannot store. */
    private static String shorten(String text, int length) {
        String clean = text.replace("\0", "");
        return clean.length() <= length ? clean : clean.substring(0, length);
    }

    record Parsed(List<NavRecord> records, List<RejectedNav> malformed) {
    }
}
