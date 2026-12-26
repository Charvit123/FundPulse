package com.fundpulse.officialnav.domain;

import com.fundpulse.calendar.api.TradingCalendar;
import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.shared.api.MarketTime;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import org.springframework.stereotype.Component;

/** Which NAV should have arrived by now. */
@Component
class ExpectedNavDate {

    /** A trading day's NAV should have arrived by this time on the next day. */
    static final LocalTime DUE_NEXT_DAY = LocalTime.of(11, 0);

    private final TradingCalendar calendar;
    private final Clock clock;

    ExpectedNavDate(TradingCalendar calendar, Clock clock) {
        this.calendar = calendar;
        this.clock = clock;
    }

    /** The latest trading day whose NAV should be here by now, or null when the calendar does not reach back. */
    LocalDate now() {
        ZonedDateTime now = clock.instant().atZone(MarketTime.IST);
        LocalDate dayAfter = now.toLocalTime().isBefore(DUE_NEXT_DAY) ? now.toLocalDate().minusDays(1)
                : now.toLocalDate();
        return calendar.sessionBefore(dayAfter).map(TradingSession::date).orElse(null);
    }
}
