package com.fundpulse.reconciliation.domain;

/** Why a day of a fund has no comparison. Never because of the size of the error. */
public enum Exclusion {
    /** Nothing was stored for the day, for example because the prices did not arrive. */
    NO_ESTIMATE,
    /** The estimates of the day stopped before the end of trading. An earlier one is not used instead. */
    ESTIMATE_NOT_NEAR_CLOSE,
    /** The last estimate was withheld, with a reason of its own. */
    ESTIMATE_WITHHELD,
    /** The rights of a source do not allow the calculation. */
    SOURCE_NOT_PERMITTED,
    /** The official NAV of the previous trading day is missing. */
    NO_BASE_NAV,
    /** The official NAV of the day itself is missing, although it was due. */
    NO_OFFICIAL_NAV,
    /** The official NAV is more than 20% away from the one before, which points to a changed unit value. */
    LARGE_NAV_CHANGE
}
