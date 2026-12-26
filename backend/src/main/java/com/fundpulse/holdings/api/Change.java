package com.fundpulse.holdings.api;

/** How something differs between two disclosed portfolios, in the order in which it is shown. Never a trade. */
public enum Change {
    /** Only in the later portfolio. */
    NEW,
    /** Only in the earlier portfolio. */
    REMOVED,
    INCREASED,
    DECREASED,
    /** Less than 0.01 percentage points. */
    UNCHANGED,
    /** In both, but a weight is not known. */
    UNKNOWN
}
