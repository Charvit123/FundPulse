package com.fundpulse.officialnav.domain;

import java.time.Instant;
import java.time.LocalDate;

/**
 * A stored NAV that is current for its day.
 *
 * @param value       exactly as published, in rupees per unit
 * @param navDate     the day the NAV applies to
 * @param revision    1, or more when the source corrected it
 * @param publishedAt when the source says it last changed its file, or null
 * @param receivedAt  when FundPulse first received this value
 */
public record OfficialNav(
        String value, LocalDate navDate, int revision, String providerCode, Instant publishedAt, Instant receivedAt) {
}
