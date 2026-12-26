package com.fundpulse.holdings.api;

/** What kind of asset a line of a portfolio is, as far as its heading says. */
public enum AssetClass {
    /** Shares of a company with an Indian ISIN. */
    EQUITY,
    FOREIGN_EQUITY,
    REIT_INVIT,
    DEBT,
    MONEY_MARKET,
    /** Cash, overnight lending such as TREPS, and net receivables or payables. */
    CASH,
    DERIVATIVE,
    /** Units of other funds. */
    MUTUAL_FUND,
    /** Listed under "Others" by the fund house. */
    OTHER
}
