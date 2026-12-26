package com.fundpulse.ingestion.adapter.portfolio;

import java.math.BigDecimal;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/**
 * Where each figure is in a sheet, found by the words of the header row. A column that is absent is -1.
 *
 * @param rupeesPerUnit what a market value is multiplied with, or null when the heading does not say lakh or crore
 */
record Columns(int name, int isin, int industry, int rating, int quantity, int value, int weight,
        BigDecimal rupeesPerUnit) {

    static final int ABSENT = -1;

    private static final Pattern NAME = Pattern.compile(
            "(name of (the )?)?(instruments?|securit(y|ies)|issuer|company)\\b.*|name of (the )?instruments?.*");
    private static final Pattern ISIN = Pattern.compile("isin\\b.*");
    private static final Pattern INDUSTRY = Pattern.compile("(industry|sector)\\b.*");
    private static final Pattern RATING = Pattern.compile("(industry.*)?rating\\b.*");
    private static final Pattern QUANTITY = Pattern.compile("(quantity|qty)\\b.*");
    private static final Pattern VALUE = Pattern.compile("(market|fair|mkt)\\b.*value.*");
    private static final Pattern WEIGHT = Pattern.compile("(%|percentage|percent)\\s*(to|of).*(net assets?|nav|aum)\\b.*");
    private static final Pattern LAKH = Pattern.compile(".*\\b(lakhs?|lacs?)\\b.*");
    private static final Pattern CRORE = Pattern.compile(".*\\b(crores?|cr)\\b.*");

    /** @param cells the texts of a row, in lower case with single spaces */
    static boolean isHeader(List<String> cells) {
        return !matching(cells, NAME).isEmpty() && !matching(cells, WEIGHT).isEmpty();
    }

    /** Returns null when a needed column is missing, or when several columns could hold the same figure. */
    static Columns of(List<String> cells) {
        List<List<Integer>> found = List.of(matching(cells, NAME), matching(cells, ISIN), matching(cells, INDUSTRY),
                matching(cells, RATING), matching(cells, QUANTITY), matching(cells, VALUE), matching(cells, WEIGHT));
        if (found.stream().anyMatch(columns -> columns.size() > 1) || found.get(1).isEmpty()) {
            return null;
        }
        int[] at = found.stream().mapToInt(columns -> columns.isEmpty() ? ABSENT : columns.getFirst()).toArray();
        return new Columns(at[0], at[1], at[2], at[3], at[4], at[5], at[6],
                at[5] == ABSENT ? null : rupeesPerUnit(cells.get(at[5])));
    }

    private static List<Integer> matching(List<String> cells, Pattern heading) {
        return IntStream.range(0, cells.size()).filter(at -> heading.matcher(cells.get(at)).matches()).boxed().toList();
    }

    private static BigDecimal rupeesPerUnit(String heading) {
        boolean lakh = LAKH.matcher(heading).matches();
        boolean crore = CRORE.matcher(heading).matches();
        if (lakh == crore) {
            return null;
        }
        return new BigDecimal(lakh ? "100000" : "10000000");
    }
}
