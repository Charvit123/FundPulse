package com.fundpulse.shared.api;

import java.util.Locale;
import java.util.regex.Pattern;

/** International Securities Identification Numbers, ISO 6166. */
public final class Isin {

    private static final Pattern FORM = Pattern.compile("[A-Z]{2}[A-Z0-9]{9}[0-9]");

    private Isin() {
    }

    /** The ISIN without spaces and in capitals, or null when its form or check digit is wrong. */
    public static String valid(String text) {
        if (text == null) {
            return null;
        }
        String isin = text.replaceAll("[\\s\\u00A0]", "").toUpperCase(Locale.ROOT);
        return FORM.matcher(isin).matches() && hasCorrectCheckDigit(isin) ? isin : null;
    }

    /** Letters count as 10 to 35. From the right, every second digit is doubled and its own digits are added. */
    private static boolean hasCorrectCheckDigit(String isin) {
        StringBuilder digits = new StringBuilder();
        isin.chars().forEach(character -> digits.append(Character.getNumericValue(character)));
        int sum = 0;
        for (int fromRight = 0; fromRight < digits.length(); fromRight++) {
            int digit = digits.charAt(digits.length() - 1 - fromRight) - '0';
            int value = fromRight % 2 == 0 ? digit : digit * 2;
            sum += value / 10 + value % 10;
        }
        return sum % 10 == 0;
    }
}
