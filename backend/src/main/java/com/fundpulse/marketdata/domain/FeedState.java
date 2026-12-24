package com.fundpulse.marketdata.domain;

import java.time.Instant;
import java.time.LocalDate;

/** How far a provider's stored prices reach. */
public record FeedState(LocalDate tradeDate, Instant pricesAsOf, Instant receivedAt) {
}
