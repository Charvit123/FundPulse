package com.fundpulse.calendar.api;

import java.time.Instant;
import java.time.LocalDate;

/**
 * One trading day.
 *
 * @param opensAt  start of continuous trading
 * @param closesAt end of continuous trading
 * @param endsAt   end of the closing auction, or the same as closesAt when there is none
 */
public record TradingSession(LocalDate date, Instant opensAt, Instant closesAt, Instant endsAt) {
}
