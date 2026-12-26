package com.fundpulse.inav.domain;

/** Why a share could not be used in an estimate. It is then never treated as unchanged. */
public enum HoldingProblem {
    /** The portfolio gives no weight, so the share is not in the coverage either. */
    NO_WEIGHT,
    NO_ISIN,
    /** The price source has no stock with this ISIN. */
    NOT_LISTED,
    /** The price source has several stocks with this ISIN. */
    AMBIGUOUS_ISIN,
    /** An event such as a split makes the prices before and after it incomparable. */
    CORPORATE_ACTION,
    NO_PRICE,
    /** Not from the current session, or much older than the newest price. A suspended stock ends up here. */
    STALE_PRICE,
    NO_PREVIOUS_CLOSE,
    /** Closes of the disclosure day are stored, but not for this stock. */
    NO_DISCLOSURE_CLOSE,
    /** More than 20% away from the previous close, which is more likely a corporate action or an error. */
    LARGE_MOVE
}
