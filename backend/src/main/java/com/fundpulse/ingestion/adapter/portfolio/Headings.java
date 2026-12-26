package com.fundpulse.ingestion.adapter.portfolio;

import static java.util.regex.Pattern.compile;

import com.fundpulse.holdings.api.AssetClass;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** The words that divide a portfolio into parts. All texts are in lower case with single spaces. */
final class Headings {

    /** The first match counts. For example, "equity futures" must not be found as equity. */
    private static final Map<Pattern, AssetClass> SECTIONS = new LinkedHashMap<>();

    static {
        SECTIONS.put(compile("derivative|futures?\\b|\\boptions?\\b|\\bswaps?\\b"), AssetClass.DERIVATIVE);
        SECTIONS.put(compile("\\breits?\\b|\\binvits?\\b|real estate investment|infrastructure investment"),
                AssetClass.REIT_INVIT);
        SECTIONS.put(compile("mutual funds?\\b|exchange traded funds?|\\betfs?\\b|alternative investment fund"),
                AssetClass.MUTUAL_FUND);
        SECTIONS.put(compile("(foreign|overseas|international).*(equit|shares|securities)|equit.*(foreign|overseas)"),
                AssetClass.FOREIGN_EQUITY);
        SECTIONS.put(compile("money market|treasury bill|t-bill|commercial papers?|certificates? of deposit"),
                AssetClass.MONEY_MARKET);
        SECTIONS.put(compile("\\bdebt\\b|\\bbonds?\\b|debentures?|government securit|\\bg-?sec|"
                + "development loans?|securiti[sz]ed|floating rate"), AssetClass.DEBT);
        SECTIONS.put(compile("^equit|equity (&|and) equity related|equity shares"), AssetClass.EQUITY);
        SECTIONS.put(compile("treps|tri-?party|\\brepo\\b|cblo|^cash\\b|net (current|receivable|payable)"),
                AssetClass.CASH);
        SECTIONS.put(compile("^others?\\b"), AssetClass.OTHER);
    }

    /** A part of the section above it, so the kind of asset stays the same. */
    private static final Pattern SUBSECTION = compile(
            "^\\W*([a-z]|[ivx]+)?\\W*(listed|unlisted|privately placed|awaiting listing|traded|non-traded|thinly traded).*");
    private static final Pattern CASH_LINE = compile(
            "^(treps|tri-?party|cblo|reverse repo|repo\\b|cash\\b|clearing corporation|net (current|receivable|payable)).*");
    private static final Pattern GRAND_TOTAL = compile("^(grand total|(total )?net assets?|total aum|total \\(aum\\)).*");
    private static final Pattern TOTAL = compile("^(sub[ -]?)?totals?\\b.*");

    private Headings() {
    }

    static boolean isGrandTotal(String text) {
        return GRAND_TOTAL.matcher(text).matches();
    }

    /** Also true for a grand total that is only called "Total". */
    static boolean isTotal(String text) {
        return TOTAL.matcher(text).matches();
    }

    static boolean isSubsection(String text) {
        return SUBSECTION.matcher(text).matches();
    }

    /** Whether a line without an ISIN is cash, lending or a balance, wherever it is in the file. */
    static boolean isCashLine(String text) {
        return CASH_LINE.matcher(text).matches();
    }

    /** Null when the heading is not known. It is never guessed. */
    static AssetClass assetClass(String heading) {
        return SECTIONS.entrySet().stream()
                .filter(section -> section.getKey().matcher(heading).find())
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(null);
    }
}
