package com.fundpulse.marketdata.api;

/**
 * A tradable security as a provider describes it.
 *
 * @param token the provider's own identifier, used to match its prices
 * @param isin  null when the provider does not supply it
 */
public record SecurityRecord(String token, String symbol, String series, String name, String isin) {
}
