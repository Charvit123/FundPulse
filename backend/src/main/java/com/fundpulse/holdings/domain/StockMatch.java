package com.fundpulse.holdings.domain;

/** Whether a line could be matched by ISIN with a stock of the price source. */
public enum StockMatch {
    MATCHED,
    /** The ISIN is valid, but the price source has no stock with it. */
    UNMATCHED,
    /** The price source has several stocks with this ISIN. */
    AMBIGUOUS,
    NO_ISIN,
    INVALID_ISIN,
    /** No price source is available to match with. */
    NOT_CHECKED,
    /** Not a share, so no stock price is expected. */
    NOT_APPLICABLE
}
