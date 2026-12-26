package com.fundpulse.performance.domain;

/** Why a return is not shown. */
public enum Unavailable {
    /** No NAV was received, or it may not be shown. */
    NO_NAV,
    /** The source of the NAVs has not allowed calculations with them. */
    NOT_PERMITTED,
    /** An IDCW option pays out part of its value, and no source of payouts exists. */
    PAYOUT_DATA_MISSING,
    /** A bonus option, or an option that the source does not name. */
    OPTION_NOT_SUPPORTED,
    /** The first NAV is later than the start of the period. */
    NOT_ENOUGH_HISTORY,
    /** No NAV within 5 days before the start of the period. */
    NO_NAV_NEAR_START,
    /** No NAV within 5 days before the common end date. */
    NO_NAV_NEAR_END
}
