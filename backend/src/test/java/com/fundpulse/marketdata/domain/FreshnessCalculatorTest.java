package com.fundpulse.marketdata.domain;

import static com.fundpulse.marketdata.api.FreshnessStatus.CURRENT;
import static com.fundpulse.marketdata.api.FreshnessStatus.DELAYED;
import static com.fundpulse.marketdata.api.FreshnessStatus.STALE;
import static com.fundpulse.marketdata.api.FreshnessStatus.UNAVAILABLE;
import static org.assertj.core.api.Assertions.assertThat;

import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.marketdata.api.FreshnessStatus;
import com.fundpulse.shared.api.MarketTime;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Times are in IST. Thursday 24 December follows Wednesday 23 December. */
class FreshnessCalculatorTest {

    private static final TradingSession WEDNESDAY = session("2026-12-23");
    private static final TradingSession THURSDAY = session("2026-12-24");

    @ParameterizedTest(name = "at {0}, prices up to {1} are {2}")
    @CsvSource({
            "2026-12-24T11:00, 2026-12-24T10:45, DELAYED",
            "2026-12-24T11:00, 2026-12-24T10:35, DELAYED",
            "2026-12-24T11:00, 2026-12-24T10:34, STALE",
            // Before delayed prices of the day can exist, the previous close is the best available.
            "2026-12-24T09:00, 2026-12-23T15:30, DELAYED",
            "2026-12-24T09:39, 2026-12-23T15:30, DELAYED",
            "2026-12-24T09:40, 2026-12-23T15:30, STALE",
            // After the close, prices stay as they are.
            "2026-12-24T23:00, 2026-12-24T15:29, DELAYED",
            "2026-12-24T23:00, 2026-12-24T14:00, STALE",
            "2026-12-24T09:00, 2026-12-22T15:30, STALE"})
    void delayedFeed(LocalDateTime now, LocalDateTime pricesAsOf, FreshnessStatus expected) {
        assertThat(FreshnessCalculator.calculate(ist(now), ist(pricesAsOf), Duration.ofMinutes(15),
                Duration.ofMinutes(10), THURSDAY, WEDNESDAY)).isEqualTo(expected);
    }

    @Test
    void holidayKeepsThePreviousSession() {
        assertThat(FreshnessCalculator.calculate(ist(LocalDateTime.parse("2026-12-25T12:00")),
                ist(LocalDateTime.parse("2026-12-24T15:30")), Duration.ofMinutes(15), Duration.ofMinutes(10),
                null, THURSDAY)).isEqualTo(DELAYED);
    }

    @Test
    void feedWithoutDelayIsCurrent() {
        Instant now = ist(LocalDateTime.parse("2026-12-24T11:00"));
        assertThat(FreshnessCalculator.calculate(now, now, Duration.ZERO, Duration.ofMinutes(10), THURSDAY, WEDNESDAY))
                .isEqualTo(CURRENT);
        assertThat(FreshnessCalculator.calculate(now, null, Duration.ZERO, Duration.ofMinutes(10), THURSDAY, WEDNESDAY))
                .isEqualTo(UNAVAILABLE);
    }

    private static TradingSession session(String date) {
        LocalDate day = LocalDate.parse(date);
        return new TradingSession(day, ist(day.atTime(9, 15)), ist(day.atTime(15, 30)), ist(day.atTime(15, 40)));
    }

    private static Instant ist(LocalDateTime time) {
        return time.atZone(MarketTime.IST).toInstant();
    }
}
