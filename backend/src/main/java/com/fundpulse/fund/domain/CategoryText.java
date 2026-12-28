package com.fundpulse.fund.domain;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A category as AMFI writes it, such as "Open Ended Schemes(Equity Scheme - Large Cap Fund)".
 *
 * @param structure null when the text does not say
 * @param group     null when the text has none
 */
public record CategoryText(SchemeStructure structure, String group, String name) {

    private static final Pattern FORM = Pattern.compile("(Open|Close|Interval)[^(]*\\((.+)\\)\\s*",
            Pattern.CASE_INSENSITIVE);

    /** Some fund houses write "Equity Schemes". It is the same group, and must not split a category into two. */
    private static String group(String text) {
        return text.replaceFirst("(?i)\\bschemes$", "Scheme");
    }

    /** A text in another form is kept whole as the name. */
    public static CategoryText of(String text) {
        Matcher form = FORM.matcher(text.strip());
        if (!form.matches()) {
            return new CategoryText(null, null, text.strip());
        }
        SchemeStructure structure = switch (form.group(1).toLowerCase(Locale.ROOT)) {
            case "open" -> SchemeStructure.OPEN_ENDED;
            case "close" -> SchemeStructure.CLOSE_ENDED;
            default -> SchemeStructure.INTERVAL;
        };
        String[] parts = form.group(2).split(" - ", 2);
        return parts.length == 1 ? new CategoryText(structure, null, parts[0].strip())
                : new CategoryText(structure, group(parts[0].strip()), parts[1].strip());
    }
}
