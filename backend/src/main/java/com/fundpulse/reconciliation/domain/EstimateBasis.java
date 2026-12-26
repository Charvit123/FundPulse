package com.fundpulse.reconciliation.domain;

/** Which estimate of a day is compared. The two are never mixed in one figure. */
public enum EstimateBasis {
    /** The last one that was stored during the session, which is what a visitor saw at the end of the day. */
    LAST_INTRADAY,
    /** The same method with the official closing prices, which are also what a fund values its shares with. */
    OFFICIAL_CLOSE
}
