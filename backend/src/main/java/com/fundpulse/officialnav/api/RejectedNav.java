package com.fundpulse.officialnav.api;

/** @param key the scheme code, or the start of the row when it has none */
public record RejectedNav(String key, Reason reason, String sourceLine) {

    public enum Reason {
        /** The row does not have the expected fields. */
        MALFORMED_ROW,
        INVALID_DATE,
        /** The NAV applies to a day that has not come yet. */
        FUTURE_DATE,
        /** Not a plain decimal number of the size and precision that can be stored exactly, for example "N.A.". */
        INVALID_VALUE,
        /** Zero, which AMFI's file has for some schemes. It is not a price. */
        ZERO_VALUE,
        /** The same file has different NAVs for the same scheme code and date. */
        CONFLICTING_ROWS,
        UNKNOWN_SCHEME,
        /** The scheme code is known, but with other ISINs, so the NAV may belong to another plan. */
        ISIN_MISMATCH
    }
}
