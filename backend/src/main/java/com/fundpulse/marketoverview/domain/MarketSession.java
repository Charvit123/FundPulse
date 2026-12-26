package com.fundpulse.marketoverview.domain;

import com.fundpulse.calendar.api.TradingSession;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Where the cash market is in its day.
 *
 * @param session null when the market does not open today
 * @param holiday name of today's market holiday, or null
 * @param next    the next session on a later day, or null when holidays are not known that far ahead
 */
public record MarketSession(LocalDate today, State state, TradingSession session, String holiday, TradingSession next) {

    public enum State {
        BEFORE_OPEN, OPEN, CLOSING_AUCTION, CLOSED, HOLIDAY, WEEKEND,
        /** The timetable of the day is not known. */
        UNKNOWN
    }

    static State stateAt(Instant now, LocalDate today, TradingSession session, String holiday) {
        if (session == null) {
            return holiday != null ? State.HOLIDAY : today.getDayOfWeek().getValue() > 5 ? State.WEEKEND : State.UNKNOWN;
        }
        if (now.isBefore(session.opensAt())) {
            return State.BEFORE_OPEN;
        }
        if (now.isBefore(session.closesAt())) {
            return State.OPEN;
        }
        return now.isBefore(session.endsAt()) ? State.CLOSING_AUCTION : State.CLOSED;
    }
}
