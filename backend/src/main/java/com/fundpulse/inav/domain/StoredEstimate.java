package com.fundpulse.inav.domain;

import java.time.Instant;
import java.time.LocalDate;

/**
 * An estimate as it was stored.
 *
 * @param method             version of the method
 * @param tradeDate          the session that it belongs to
 * @param valuationTime      the newest price time of the feed
 * @param baseNavDate        the only day whose official NAV may be its base
 * @param disclosureProvider null when there was no portfolio. The same applies to disclosedOn
 * @param disclosedOn        the day that the portfolio was held
 * @param estimate           without its holdings
 */
public record StoredEstimate(
        long id,
        long schemeId,
        String method,
        LocalDate tradeDate,
        Instant valuationTime,
        Instant calculatedAt,
        LocalDate baseNavDate,
        String priceProvider,
        String disclosureProvider,
        LocalDate disclosedOn,
        int pricedHoldings,
        int unpricedHoldings,
        Estimate estimate) {
}
