package com.fundpulse.ingestion.adapter.portfolio;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Finds the scheme and the day in the texts above a portfolio. */
final class TitleReader {

    /** Such as "30 November 2026", "30th Nov, 2026" and "30-Nov-2026". */
    private static final Pattern DAY_FIRST = Pattern.compile(
            "\\b(\\d{1,2})(?:st|nd|rd|th)?[\\s./,-]*([a-z]{3,9})\\.?[\\s./,-]*(\\d{4})\\b", Pattern.CASE_INSENSITIVE);
    /** Such as "November 30, 2026". */
    private static final Pattern MONTH_FIRST = Pattern.compile(
            "\\b([a-z]{3,9})\\.?\\s*(\\d{1,2})(?:st|nd|rd|th)?[\\s,]+(\\d{4})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern PORTFOLIO_DAY = Pattern.compile("\\bas (on|at|of)\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern BEFORE_NAME = Pattern.compile(
            "^((scheme name|name of (the )?scheme|scheme)\\s*[:-]|"
                    + "((monthly|fortnightly|half[ -]?yearly) )?portfolio( statement| disclosure)? (of|for))\\s*",
            Pattern.CASE_INSENSITIVE);
    /** Only descriptions of a scheme. Other additions, such as "Series II", can mean another scheme. */
    private static final Pattern AFTER_NAME = Pattern.compile(
            "\\s*(\\(\\s*(an? )?(open|close|interval|formerly|erstwhile|earlier known)|[,-]?\\s*(portfolio )?as (on|at|of)\\b)"
                    + ".*$",
            Pattern.CASE_INSENSITIVE);

    private TitleReader() {
    }

    /** The text without the words that commonly surround a scheme's name. */
    static String schemeName(String text) {
        return AFTER_NAME.matcher(BEFORE_NAME.matcher(text.strip()).replaceFirst("")).replaceFirst("").strip();
    }

    /**
     * The days that the portfolio could be of. Days after "as on" come first: when there are any, others are ignored.
     * Dates such as 05/06/2026 are not read, because they do not say which number is the month.
     */
    static Set<LocalDate> days(List<String> titles) {
        Set<LocalDate> marked = new TreeSet<>();
        for (String title : titles) {
            Matcher marker = PORTFOLIO_DAY.matcher(title);
            if (marker.find()) {
                marked.addAll(daysIn(title.substring(marker.end())));
            }
        }
        if (!marked.isEmpty()) {
            return marked;
        }
        Set<LocalDate> all = new TreeSet<>();
        titles.forEach(title -> all.addAll(daysIn(title)));
        return all;
    }

    private static Set<LocalDate> daysIn(String text) {
        Set<LocalDate> days = new TreeSet<>();
        DAY_FIRST.matcher(text).results().forEach(date -> add(days, date.group(1), date.group(2), date.group(3)));
        MONTH_FIRST.matcher(text).results().forEach(date -> add(days, date.group(2), date.group(1), date.group(3)));
        return days;
    }

    private static void add(Set<LocalDate> days, String day, String monthName, String year) {
        Stream.of(Month.values())
                .filter(month -> month.getDisplayName(TextStyle.FULL, Locale.ENGLISH).toLowerCase(Locale.ROOT)
                        .startsWith(monthName.toLowerCase(Locale.ROOT)) || monthName.equalsIgnoreCase("sept")
                        && month == Month.SEPTEMBER)
                .findFirst()
                .ifPresent(month -> {
                    try {
                        days.add(LocalDate.of(Integer.parseInt(year), month, Integer.parseInt(day)));
                    } catch (DateTimeException e) {
                        // A day such as 31 November does not exist, so the text has no usable date.
                    }
                });
    }
}
