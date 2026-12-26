package com.fundpulse.calendar.api;

import java.time.LocalDate;
import java.util.Optional;

public interface TradingCalendar {

    /** The session on a date, or empty on weekends, holidays and dates before the first known timetable. */
    Optional<TradingSession> sessionOn(LocalDate date);

    /** The latest session on a day before the given date. */
    Optional<TradingSession> sessionBefore(LocalDate date);

    /** The first session on a day after the given date, or empty when holidays are not known that far ahead. */
    Optional<TradingSession> sessionAfter(LocalDate date);

    /** The name of the market holiday on a date, or empty when it is none. */
    Optional<String> holidayOn(LocalDate date);

    /** The last day for which all holidays are known. After it, a holiday looks like a trading day. */
    LocalDate holidaysKnownUntil();
}
