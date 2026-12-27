package com.fundpulse.inav.domain;

import com.fundpulse.calendar.api.TradingCalendar;
import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.inav.domain.IndicativeNavService.Unavailable;
import com.fundpulse.marketdata.api.FreshnessCalculator;
import com.fundpulse.marketdata.api.FreshnessStatus;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.UsageRight;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** Which stored estimates may be shown now, and how fresh they are. Every page with estimates uses these rules. */
@Component
class EstimateAccess {

    /** An estimate is stale when no newer one came for this long, on top of the delay of the prices. */
    private static final Duration TOLERANCE = Duration.ofMinutes(15);

    private final EstimateRelease release;
    private final TradingCalendar calendar;
    private final DataProviders providers;
    private final Clock clock;

    EstimateAccess(EstimateRelease release, TradingCalendar calendar, DataProviders providers, Clock clock) {
        this.release = release;
        this.calendar = calendar;
        this.providers = providers;
        this.clock = clock;
    }

    Gate gate() {
        LocalDate today = MarketTime.dateOf(clock.instant());
        return new Gate(
                providers.displayable().stream()
                        .filter(provider -> provider.allows(UsageRight.DERIVE, today))
                        .collect(Collectors.toMap(DataProvider::code, Function.identity())),
                release.categories(),
                release.mayBeShown(today));
    }

    /** Whether visitors must be told that the accuracy of the estimates has not been checked. */
    boolean isUnverified() {
        return release.isUnverified(MarketTime.dateOf(clock.instant()));
    }

    FreshnessStatus freshness(Instant valuation, DataProvider priceProvider) {
        Instant now = clock.instant();
        LocalDate today = MarketTime.dateOf(now);
        return FreshnessCalculator.calculate(now, valuation, priceProvider.declaredDelay(), TOLERANCE,
                calendar.sessionOn(today).orElse(null), calendar.sessionBefore(today).orElse(null));
    }

    /** Whether the prices of a session have all arrived by now, so that nothing new will follow. */
    boolean hasEnded(LocalDate tradeDate, DataProvider priceProvider) {
        Instant newestPossible = clock.instant().minus(priceProvider.declaredDelay());
        return calendar.sessionOn(tradeDate).map(TradingSession::endsAt)
                .map(end -> !newestPossible.isBefore(end)).orElse(true);
    }

    /**
     * Decides at the time of the request, so that a withdrawn right or release takes effect at once.
     *
     * @param usable     sources whose data may be shown and used in calculations
     * @param categories approved for the method
     * @param released   whether estimates from real data may be shown
     */
    record Gate(Map<String, DataProvider> usable, Set<String> categories, boolean released) {

        /** Null when the estimate may be shown. */
        Unavailable check(String categoryCode, StoredEstimate stored) {
            return categoryCode == null || !categories.contains(categoryCode)
                    ? Unavailable.CATEGORY_NOT_SUPPORTED : check(stored);
        }

        /** For a fund whose category is supported. */
        Unavailable check(StoredEstimate stored) {
            if (stored == null) {
                return Unavailable.NOT_CALCULATED;
            }
            if (!codes(stored).allMatch(usable::containsKey)) {
                return Unavailable.NOT_PERMITTED;
            }
            boolean demo = sources(stored).anyMatch(DataProvider::synthetic);
            return released || demo ? null : Unavailable.NOT_RELEASED;
        }

        Stream<DataProvider> sources(StoredEstimate stored) {
            return codes(stored).map(usable::get);
        }

        private static Stream<String> codes(StoredEstimate stored) {
            return Stream.of(stored.priceProvider(), stored.disclosureProvider()).filter(Objects::nonNull).distinct();
        }
    }
}
