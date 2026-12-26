package com.fundpulse.inav.api;

/** Lets an operator start the estimate jobs now. Repeating them adds nothing. Each runs to the end before it returns. */
public interface EstimateOperations {

    /** @return how it went, as a code such as SUCCEEDED or MARKET_CLOSED */
    String estimateNow();

    /** The estimates from the official closes of the last finished session. */
    String estimateFromCloses();
}
