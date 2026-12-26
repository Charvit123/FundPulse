package com.fundpulse.holdings.api;

/**
 * A problem in a portfolio file, for operators.
 *
 * @param row    null when the problem concerns the whole sheet
 * @param source the line or text with the problem, or null
 */
public record DisclosureIssue(String sheet, Integer row, Reason reason, String source) {

    public enum Effect {
        PORTFOLIO_REJECTED,
        /** The sheet has no portfolio to read. */
        SHEET_SKIPPED,
        LINE_NOT_STORED,
        /** Everything is stored, and the unusable figure is missing. */
        STORED
    }

    public enum Reason {
        NO_HOLDINGS_TABLE(Effect.SHEET_SKIPPED),
        HIDDEN_SHEET(Effect.SHEET_SKIPPED),
        /** The ISIN column is missing, or two columns could hold the same figure. */
        COLUMNS_UNCLEAR(Effect.PORTFOLIO_REJECTED),
        TOO_MANY_ROWS(Effect.PORTFOLIO_REJECTED),
        NO_HOLDINGS(Effect.PORTFOLIO_REJECTED),
        DATE_NOT_FOUND(Effect.PORTFOLIO_REJECTED),
        DATE_AMBIGUOUS(Effect.PORTFOLIO_REJECTED),
        IMPLAUSIBLE_DATE(Effect.PORTFOLIO_REJECTED),
        UNKNOWN_SCHEME(Effect.PORTFOLIO_REJECTED),
        SCHEME_AMBIGUOUS(Effect.PORTFOLIO_REJECTED),
        /** The weights do not add up to between 98% and 102%. */
        WEIGHTS_DO_NOT_ADD_UP(Effect.PORTFOLIO_REJECTED),
        /** The file has different portfolios for the same scheme and day. None is used. */
        CONFLICTING_PORTFOLIOS(Effect.PORTFOLIO_REJECTED),

        /** The line has figures, but neither a name nor an ISIN. */
        UNIDENTIFIED_LINE(Effect.LINE_NOT_STORED),
        LINE_AFTER_TOTAL(Effect.LINE_NOT_STORED),

        /** The heading does not say lakh or crore, so no market value is used. */
        VALUE_UNIT_UNKNOWN(Effect.STORED),
        /** The lines add up to another total than the file states. */
        TOTAL_DIFFERS(Effect.STORED),
        MISSING_NAME(Effect.STORED),
        INVALID_ISIN(Effect.STORED),
        /** The same ISIN is on several lines. All are kept, because it can be correct. */
        REPEATED_ISIN(Effect.STORED),
        UNKNOWN_ASSET_CLASS(Effect.STORED),
        INVALID_QUANTITY(Effect.STORED),
        INVALID_VALUE(Effect.STORED),
        MISSING_WEIGHT(Effect.STORED),
        /** For example a sign that means "less than 0.01%". */
        WEIGHT_NOT_A_NUMBER(Effect.STORED);

        private final Effect effect;

        Reason(Effect effect) {
            this.effect = effect;
        }

        public Effect effect() {
            return effect;
        }
    }
}
