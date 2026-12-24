package com.fundpulse.calendar.api;

import java.time.LocalDate;
import java.util.Optional;

public interface TradingCalendar {

    /** The session on a date, or empty on weekends, holidays and dates before the first known timetable. */
    Optional<TradingSession> sessionOn(LocalDate date);

    /** The latest session on a day before the given date. */
    Optional<TradingSession> sessionBefore(LocalDate date);
}
