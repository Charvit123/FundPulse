package com.fundpulse.calendar.persistence;

import com.fundpulse.calendar.api.TradingCalendar;
import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.shared.api.MarketTime;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;
import java.util.stream.IntStream;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcTradingCalendar implements TradingCalendar {

    /** Longer than any run of consecutive market holidays. */
    private static final int LONGEST_BREAK_DAYS = 15;

    private final JdbcClient jdbc;

    JdbcTradingCalendar(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<TradingSession> sessionOn(LocalDate date) {
        Optional<Times> exception = times("""
                SELECT open_time, close_time, end_time FROM market_calendar_exception WHERE trade_date = :date
                """, date);
        if (exception.isPresent()) {
            return exception.filter(times -> times.open() != null).map(times -> session(date, times));
        }
        if (date.getDayOfWeek() == DayOfWeek.SATURDAY || date.getDayOfWeek() == DayOfWeek.SUNDAY) {
            return Optional.empty();
        }
        return times("""
                SELECT open_time, close_time, end_time FROM market_timetable
                WHERE effective_from <= :date ORDER BY effective_from DESC LIMIT 1
                """, date).map(times -> session(date, times));
    }

    @Override
    public Optional<TradingSession> sessionBefore(LocalDate date) {
        return IntStream.rangeClosed(1, LONGEST_BREAK_DAYS)
                .mapToObj(date::minusDays)
                .map(this::sessionOn)
                .flatMap(Optional::stream)
                .findFirst();
    }

    @Override
    public Optional<TradingSession> sessionAfter(LocalDate date) {
        LocalDate knownUntil = holidaysKnownUntil();
        return IntStream.rangeClosed(1, LONGEST_BREAK_DAYS)
                .mapToObj(date::plusDays)
                .takeWhile(day -> !day.isAfter(knownUntil))
                .map(this::sessionOn)
                .flatMap(Optional::stream)
                .findFirst();
    }

    @Override
    public Optional<String> holidayOn(LocalDate date) {
        return jdbc.sql("SELECT description FROM market_calendar_exception WHERE trade_date = :date AND open_time IS NULL")
                .param("date", date)
                .query(String.class)
                .optional();
    }

    @Override
    public LocalDate holidaysKnownUntil() {
        return LocalDate.of(jdbc.sql("SELECT max(year) FROM market_calendar_year").query(Integer.class).single(), 12, 31);
    }

    private Optional<Times> times(String sql, LocalDate date) {
        return jdbc.sql(sql)
                .param("date", date)
                .query((rs, row) -> new Times(
                        rs.getObject("open_time", LocalTime.class),
                        rs.getObject("close_time", LocalTime.class),
                        rs.getObject("end_time", LocalTime.class)))
                .optional();
    }

    private static TradingSession session(LocalDate date, Times times) {
        return new TradingSession(date, at(date, times.open()), at(date, times.close()), at(date, times.end()));
    }

    private static Instant at(LocalDate date, LocalTime time) {
        return date.atTime(time).atZone(MarketTime.IST).toInstant();
    }

    private record Times(LocalTime open, LocalTime close, LocalTime end) {
    }
}
