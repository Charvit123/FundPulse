package com.fundpulse.marketdata.domain;

import com.fundpulse.calendar.api.TradingCalendar;
import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.marketdata.persistence.PriceRepository;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.UsageRight;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class MarketDataService {

    static final Duration TOLERANCE = Duration.ofMinutes(10);

    private final DataProviders providers;
    private final TradingCalendar calendar;
    private final PriceRepository prices;
    private final Clock clock;

    MarketDataService(DataProviders providers, TradingCalendar calendar, PriceRepository prices, Clock clock) {
        this.providers = providers;
        this.calendar = calendar;
        this.prices = prices;
        this.clock = clock;
    }

    public Feed feed() {
        Instant now = clock.instant();
        LocalDate date = MarketTime.dateOf(now);
        TradingSession today = calendar.sessionOn(date).orElse(null);
        boolean marketOpen = today != null && !now.isBefore(today.opensAt()) && now.isBefore(today.closesAt());

        DataProvider provider = providers.activePriceProvider().orElse(null);
        if (provider == null) {
            return Feed.unavailable(null, marketOpen, UnavailableReason.PROVIDER_NOT_CONFIGURED);
        }
        if (!provider.allows(UsageRight.DISPLAY, date)) {
            return Feed.unavailable(provider, marketOpen, UnavailableReason.DISPLAY_RIGHTS_NOT_CONFIRMED);
        }
        FeedState state = prices.feedState(provider.code()).orElse(null);
        if (state == null) {
            return Feed.unavailable(provider, marketOpen, UnavailableReason.NO_PRICES_RECEIVED);
        }
        FreshnessStatus status = FreshnessCalculator.calculate(now, state.pricesAsOf(), provider.declaredDelay(),
                TOLERANCE, today, calendar.sessionBefore(date).orElse(null));
        return new Feed(provider, status, null, marketOpen, state);
    }

    /** Prices may only be read through a feed, so that display rights are always checked first. */
    public PricePage latestPrices(Feed feed, List<String> symbols, int page, int size) {
        if (feed.status() == FreshnessStatus.UNAVAILABLE) {
            return new PricePage(List.of(), 0);
        }
        String provider = feed.provider().code();
        return new PricePage(
                prices.latest(provider, symbols, size, (long) page * size),
                prices.countPriced(provider, symbols));
    }

    public enum UnavailableReason {
        PROVIDER_NOT_CONFIGURED, DISPLAY_RIGHTS_NOT_CONFIRMED, NO_PRICES_RECEIVED
    }

    public record PricePage(List<StockPrice> prices, long total) {
    }

    /** @param provider null when none is configured; state is null when unavailable */
    public record Feed(
            DataProvider provider,
            FreshnessStatus status,
            UnavailableReason reason,
            boolean marketOpen,
            FeedState state) {

        static Feed unavailable(DataProvider provider, boolean marketOpen, UnavailableReason reason) {
            return new Feed(provider, FreshnessStatus.UNAVAILABLE, reason, marketOpen, null);
        }

        /** A stock with no price on the feed's latest day has not traded since, so its price is old. */
        public FreshnessStatus statusOf(StockPrice price) {
            return price.tradeDate().isBefore(state.tradeDate()) ? FreshnessStatus.STALE : status;
        }
    }
}
