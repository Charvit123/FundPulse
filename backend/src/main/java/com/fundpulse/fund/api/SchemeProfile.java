package com.fundpulse.fund.api;

/**
 * A fund with one portfolio.
 *
 * @param openEnded false when the source says otherwise or says nothing
 * @param ended     whether a source says that it was closed or merged into another fund
 */
public record SchemeProfile(long id, boolean openEnded, boolean ended) {
}
