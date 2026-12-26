package com.fundpulse.marketdata.api;

/** Recorded events of securities, such as a new ISIN. Only from sources that may be shown and used in calculations. */
public interface SecurityHistory {

    SecurityEvents events();
}
