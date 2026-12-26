package com.fundpulse.marketdata.domain;

import com.fundpulse.calendar.api.TradingCalendar;
import com.fundpulse.calendar.api.TradingSession;
import com.fundpulse.marketdata.api.EstimatePrices;
import com.fundpulse.marketdata.persistence.CorporateActionRepository;
import com.fundpulse.marketdata.persistence.PriceRepository;
import com.fundpulse.marketdata.persistence.PriceRepository.DailyQuote;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.UsageRight;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class EstimatePriceReader implements EstimatePrices {

    /** Two series of one stock share a symbol. The one that traded last is used. */
    private static final Comparator<StockPrice> LAST_TRADED = Comparator
            .comparing(StockPrice::sourceTime, Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(StockPrice::series, Comparator.reverseOrder());

    private final DataProviders providers;
    private final TradingCalendar calendar;
    private final PriceRepository prices;
    private final CorporateActionRepository corporateActions;
    private final FreshnessSettings settings;
    private final Clock clock;

    EstimatePriceReader(DataProviders providers, TradingCalendar calendar, PriceRepository prices,
            CorporateActionRepository corporateActions, FreshnessSettings settings, Clock clock) {
        this.providers = providers;
        this.calendar = calendar;
        this.prices = prices;
        this.corporateActions = corporateActions;
        this.settings = settings;
        this.clock = clock;
    }

    @Override
    public Optional<Reach> reach() {
        return usableProvider().flatMap(provider -> prices.feedState(provider.code())
                .map(state -> new Reach(provider, state.pricesAsOf())));
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<Snapshot> read(Collection<String> isins, Collection<LocalDate> disclosureDays) {
        return reach().map(reach -> read(reach, isins, disclosureDays));
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<Snapshot> readCloses(
            LocalDate tradeDate, Collection<String> isins, Collection<LocalDate> disclosureDays) {
        TradingSession session = calendar.sessionOn(tradeDate).orElse(null);
        DataProvider provider = usableProvider().orElse(null);
        if (session == null || provider == null) {
            return Optional.empty();
        }
        List<String> isinSources = isinSources();
        List<DailyQuote> closing = prices.dailyQuotes(provider.code(), isins, isinSources, tradeDate);
        if (closing.stream().allMatch(quote -> quote.close() == null)) {
            return Optional.empty();
        }
        LocalDate sessionBefore = calendar.sessionBefore(tradeDate).map(TradingSession::date).orElse(null);
        Map<String, BigDecimal> closesBefore = sessionBefore == null ? Map.of()
                : prices.closes(provider.code(), isins, isinSources, Set.of(sessionBefore))
                        .getOrDefault(sessionBefore, Map.of());
        Map<String, Quote> quotes = new HashMap<>();
        Set<String> ambiguous = new HashSet<>();
        closing.stream().collect(Collectors.groupingBy(DailyQuote::isin)).forEach((isin, stocks) -> {
            if (stocks.stream().map(DailyQuote::symbol).distinct().count() > 1) {
                ambiguous.add(isin);
                return;
            }
            // The first one has the largest volume, as for the closes of the disclosure day.
            DailyQuote stock = stocks.getFirst();
            quotes.put(isin, stock.close() == null ? new Quote(stock.symbol(), null, null, false, null)
                    : new Quote(stock.symbol(), stock.close(), session.endsAt(), false,
                            stock.previousClose() != null ? stock.previousClose() : closesBefore.get(isin)));
        });
        return Optional.of(new Snapshot(new Reach(provider, session.endsAt()), quotes, ambiguous,
                closes(provider.code(), isins, isinSources, disclosureDays),
                corporateActions(provider, isins, tradeDate)));
    }

    private Optional<DataProvider> usableProvider() {
        LocalDate today = MarketTime.dateOf(clock.instant());
        return providers.activePriceProvider()
                .filter(provider -> provider.allows(UsageRight.DISPLAY, today))
                .filter(provider -> provider.allows(UsageRight.DERIVE, today));
    }

    private List<String> isinSources() {
        return providers.displayable().stream().map(DataProvider::code).toList();
    }

    private Snapshot read(Reach reach, Collection<String> isins, Collection<LocalDate> disclosureDays) {
        LocalDate today = MarketTime.dateOf(reach.pricesAsOf());
        LocalDate sessionBefore = calendar.sessionBefore(today).map(TradingSession::date).orElse(null);
        List<String> isinSources = isinSources();
        String provider = reach.provider().code();

        Map<String, Quote> quotes = new HashMap<>();
        Set<String> ambiguous = new HashSet<>();
        prices.latestByIsin(provider, isins, isinSources).stream()
                .collect(Collectors.groupingBy(StockPrice::isin))
                .forEach((isin, stocks) -> {
                    if (stocks.stream().map(StockPrice::symbol).distinct().count() > 1) {
                        ambiguous.add(isin);
                    } else {
                        quotes.put(isin, quote(stocks.stream().max(LAST_TRADED).orElseThrow(), reach, today,
                                sessionBefore));
                    }
                });
        return new Snapshot(reach, quotes, ambiguous, closes(provider, isins, isinSources, disclosureDays),
                corporateActions(reach.provider(), isins, today));
    }

    private Quote quote(StockPrice stock, Reach reach, LocalDate today, LocalDate sessionBefore) {
        if (stock.lastPrice() == null) {
            return new Quote(stock.symbol(), null, null, false, null);
        }
        Instant staleBefore = reach.pricesAsOf().minus(settings.stockStaleAfter());
        boolean stale = !stock.tradeDate().equals(today) || stock.sourceTime().isBefore(staleBefore);
        return new Quote(stock.symbol(), stock.lastPrice(), stock.sourceTime(), stale,
                QuotedPrice.of(stock, sessionBefore).previousClose());
    }

    /** A close of an earlier session is never used instead, because the weights would then belong to another day. */
    private Map<LocalDate, Map<String, BigDecimal>> closes(String provider, Collection<String> isins,
            Collection<String> isinSources, Collection<LocalDate> disclosureDays) {
        Map<LocalDate, LocalDate> sessions = new HashMap<>();
        disclosureDays.forEach(day -> calendar.sessionBefore(day.plusDays(1))
                .ifPresent(session -> sessions.put(day, session.date())));
        Map<LocalDate, Map<String, BigDecimal>> stored =
                prices.closes(provider, isins, isinSources, Set.copyOf(sessions.values()));
        Map<LocalDate, Map<String, BigDecimal>> closes = new HashMap<>();
        sessions.forEach((day, session) -> {
            if (stored.containsKey(session)) {
                closes.put(day, stored.get(session));
            }
        });
        return closes;
    }

    private CorporateActions corporateActions(DataProvider provider, Collection<String> isins, LocalDate today) {
        if (provider.synthetic()) {
            // Invented companies have none.
            return new CorporateActions(Map.of(), List.of(new Period(LocalDate.MIN, LocalDate.MAX)));
        }
        List<String> sources = corporateActions.sources().stream()
                .filter(code -> providers.find(code).orElseThrow().allows(UsageRight.DERIVE, today))
                .toList();
        return new CorporateActions(corporateActions.upTo(today, isins, sources), corporateActions.known(sources));
    }
}
