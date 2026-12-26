package com.fundpulse.overlap.domain;

/** Why the portfolios of several funds are not like-for-like. */
public enum OverlapWarning {
    DIFFERENT_PORTFOLIO_DATES,
    /** Industry names of different fund houses, which need not mean the same. */
    DIFFERENT_INDUSTRY_NAMES,
    /** Two of the plans belong to one fund, so their portfolios are equal. */
    SAME_FUND
}
