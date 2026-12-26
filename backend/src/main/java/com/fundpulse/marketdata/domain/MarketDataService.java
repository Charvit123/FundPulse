package com.fundpulse.marketdata.domain;

import com.fundpulse.calendar.api.TradingCalendar;
import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.marketdata.api.FreshnessCalculator;
import com.fundpulse.marketdata.api.FreshnessStatus;
import com.fundpulse.marketdata.api.PriceFeed;
import com.fundpulse.marketdata.api.PriceMonitor;
import com.fundpulse.marketdata.persistence.PriceRepository;
import com.fundpulse.marketdata.persistence.PriceRepository.Counts;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.UsageRight;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
public class MarketDataService implements PriceMonitor, PriceFeed {

    static final Duration TOLERANCE = Duration.ofMinutes(10);

    private final DataProviders providers;
    private final TradingCalendar calendar;
    private final PriceRepository prices;
    private final FreshnessSettings settings;
    private final Clock clock;

    MarketDataService(DataProviders providers, TradingCalendar calendar, PriceRepository prices,
            FreshnessSettings settings, Clock clock) {
        this.providers = providers;
        this.calendar = calendar;
        this.prices = prices;
        this.settings = settings;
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
        return new Feed(provider, freshness(provider, state, now), null, marketOpen, state,
                state.pricesAsOf().minus(settings.stockStaleAfter()));
    }

    @Override
    public FeedStatus status() {
        Feed feed = feed();
        return new FeedStatus(feed.provider(), feed.status(), feed.reason() == null ? null : feed.reason().name(),
                feed.state() == null ? null : feed.state().pricesAsOf(),
                feed.state() == null ? null : feed.state().receivedAt());
    }

    private FreshnessStatus freshness(DataProvider provider, FeedState state, Instant now) {
        LocalDate date = MarketTime.dateOf(now);
        return FreshnessCalculator.calculate(now, state == null ? null : state.pricesAsOf(), provider.declaredDelay(),
                TOLERANCE, calendar.sessionOn(date).orElse(null), calendar.sessionBefore(date).orElse(null));
    }

    @Override
    public Snapshot snapshot(String providerCode) {
        DataProvider provider = providers.find(providerCode).orElseThrow();
        FeedState state = prices.feedState(providerCode).orElse(null);
        Counts counts = prices.counts(providerCode,
                state == null ? null : state.pricesAsOf().minus(settings.stockStaleAfter()));
        return new Snapshot(freshness(provider, state, clock.instant()), state == null ? null : state.pricesAsOf(),
                state == null ? null : state.receivedAt(), counts.listedOn(), counts.listed(), counts.withoutIsin(),
                counts.neverPriced(), counts.stale(), counts.latestDaily());
    }

    /** Prices may only be read through a feed, so that display rights are always checked first. */
    public PricePage latestPrices(Feed feed, List<String> symbols, int page, int size) {
        if (feed.status() == FreshnessStatus.UNAVAILABLE) {
            return new PricePage(List.of(), 0);
        }
        String provider = feed.provider().code();
        List<String> isinSources = providers.displayable().stream().map(DataProvider::code).toList();
        Map<LocalDate, Optional<LocalDate>> sessionsBefore = new HashMap<>();
        List<QuotedPrice> quoted = prices.latest(provider, symbols, isinSources, size, (long) page * size).stream()
                .map(price -> QuotedPrice.of(price, sessionsBefore.computeIfAbsent(price.tradeDate(),
                        date -> calendar.sessionBefore(date).map(TradingSession::date)).orElse(null)))
                .toList();
        return new PricePage(quoted, prices.countPriced(provider, symbols));
    }

    public enum UnavailableReason {
        PROVIDER_NOT_CONFIGURED, DISPLAY_RIGHTS_NOT_CONFIRMED, NO_PRICES_RECEIVED
    }

    public record PricePage(List<QuotedPrice> prices, long total) {
    }

    /**
     * @param provider    null when none is configured
     * @param state       null when unavailable
     * @param staleBefore a stock whose price is older than this is stale. Null when unavailable
     */
    public record Feed(
            DataProvider provider,
            FreshnessStatus status,
            UnavailableReason reason,
            boolean marketOpen,
            FeedState state,
            Instant staleBefore) {

        static Feed unavailable(DataProvider provider, boolean marketOpen, UnavailableReason reason) {
            return new Feed(provider, FreshnessStatus.UNAVAILABLE, reason, marketOpen, null, null);
        }

        /** A stock that has not traded for long is stale, even while the feed itself works. */
        public FreshnessStatus statusOf(StockPrice price) {
            boolean old = price.tradeDate().isBefore(state.tradeDate()) || price.sourceTime().isBefore(staleBefore);
            return old ? FreshnessStatus.STALE : status;
        }
    }
}
