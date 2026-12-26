package com.fundpulse.marketdata.domain;

import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.marketdata.api.FreshnessStatus;
import java.time.Duration;
import java.time.Instant;

/** Compares the newest stored price time with the time the feed should have reached by now. */
public final class FreshnessCalculator {

    private FreshnessCalculator() {
    }

    /**
     * @param today    today's session, or null when the market does not open today
     * @param previous the latest session before today, or null if unknown
     */
    public static FreshnessStatus calculate(
            Instant now,
            Instant pricesAsOf,
            Duration declaredDelay,
            Duration tolerance,
            TradingSession today,
            TradingSession previous) {
        if (pricesAsOf == null) {
            return FreshnessStatus.UNAVAILABLE;
        }
        Instant expected = expectedTime(now.minus(declaredDelay), tolerance, today, previous);
        if (expected != null && pricesAsOf.isBefore(expected.minus(tolerance))) {
            return FreshnessStatus.STALE;
        }
        return declaredDelay.isZero() ? FreshnessStatus.CURRENT : FreshnessStatus.DELAYED;
    }

    private static Instant expectedTime(
            Instant newestPossible, Duration tolerance, TradingSession today, TradingSession previous) {
        if (today != null && !newestPossible.isBefore(today.opensAt().plus(tolerance))) {
            return newestPossible.isBefore(today.closesAt()) ? newestPossible : today.closesAt();
        }
        return previous == null ? null : previous.closesAt();
    }
}
