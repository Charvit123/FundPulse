package com.fundpulse.inav.domain;

/** Why a fund of a supported category has no estimate. */
public enum WithheldReason {
    NOT_OPEN_ENDED,
    /** Closed or merged into another fund. */
    FUND_ENDED,
    /** None was received, or its source does not allow calculations. */
    NO_PORTFOLIO,
    PORTFOLIO_TOO_OLD,
    TOO_LITTLE_EQUITY,
    TOO_MUCH_FOREIGN_EQUITY,
    TOO_MANY_DERIVATIVES,
    /** Too many lines whose kind of asset is not known. */
    TOO_MUCH_UNCLASSIFIED,
    /** No source says whether there were splits, bonus issues or dividends. */
    CORPORATE_ACTIONS_UNKNOWN,
    LOW_COVERAGE
}
