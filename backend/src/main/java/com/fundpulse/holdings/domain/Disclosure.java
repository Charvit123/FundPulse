package com.fundpulse.holdings.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * A stored portfolio that is current for its day.
 *
 * @param asOf        the day the portfolio was held
 * @param revision    1, or more when the stored figures changed later
 * @param sourceUrl   null when not recorded
 * @param publishedOn null when not recorded
 * @param statedTotal fraction of net assets, or null when the source gives no total
 */
public record Disclosure(long id, LocalDate asOf, int revision, String providerCode, String sourceUrl,
        LocalDate publishedOn, BigDecimal statedTotal, int holdingCount, Instant receivedAt) {
}
