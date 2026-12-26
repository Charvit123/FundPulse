package com.fundpulse.marketdata.web;

import com.fundpulse.marketdata.api.FreshnessStatus;
import com.fundpulse.marketdata.domain.MarketDataService;
import com.fundpulse.marketdata.domain.MarketDataService.Feed;
import com.fundpulse.marketdata.domain.MarketDataService.PricePage;
import com.fundpulse.marketdata.domain.MarketDataService.UnavailableReason;
import com.fundpulse.marketdata.domain.QuotedPrice;
import com.fundpulse.marketdata.domain.QuotedPrice.ChangeUnavailable;
import com.fundpulse.marketdata.domain.QuotedPrice.PreviousCloseSource;
import com.fundpulse.marketdata.domain.StockPrice;
import com.fundpulse.shared.api.PageInfo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/market-data")
@Tag(name = "Market data", description = "Stock prices with their source, delay and age. Never real time.")
class MarketDataController {

    private final MarketDataService service;

    MarketDataController(MarketDataService service) {
        this.service = service;
    }

    @GetMapping("/status")
    @Operation(summary = "Where stock prices come from and how old they are")
    ResponseEntity<FeedStatus> status() {
        return cached(FeedStatus.from(service.feed()));
    }

    @GetMapping("/prices")
    @Operation(summary = "Latest stored price of each stock",
            description = "Prices are in INR, as decimal strings. Times are UTC. A price that is not available is "
                    + "left out, never shown as zero.")
    ResponseEntity<PriceList> prices(
            @RequestParam(defaultValue = "") @Size(max = 100)
            List<@Pattern(regexp = "[A-Z0-9&-]{1,20}", message = "must be an upper-case stock symbol") String> symbols,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(100) int size) {
        Feed feed = service.feed();
        PricePage result = service.latestPrices(feed, symbols, page, size);
        return cached(new PriceList(
                result.prices().stream().map(price -> Price.from(price, feed)).toList(),
                new PageInfo(page, size, result.total()),
                FeedStatus.from(feed)));
    }

    private static <T> ResponseEntity<T> cached(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(java.time.Duration.ofSeconds(30)).cachePublic())
                .body(body);
    }

    record PriceList(List<Price> data, PageInfo page, FeedStatus feed) {
    }

    record Price(
            String symbol,
            String series,
            String name,
            String isin,
            String currency,
            String lastPrice,
            String previousClose,
            PreviousCloseSource previousCloseSource,
            String changePercent,
            ChangeUnavailable changeUnavailableReason,
            Long volume,
            LocalDate tradeDate,
            Instant priceAt,
            FreshnessStatus status) {

        static Price from(QuotedPrice quoted, Feed feed) {
            StockPrice price = quoted.price();
            return new Price(price.symbol(), price.series(), price.name(), price.isin(), "INR",
                    text(price.lastPrice()), text(quoted.previousClose()), quoted.source(),
                    text(quoted.changePercent()), quoted.changeUnavailable(),
                    price.volume(), price.tradeDate(), price.sourceTime(), feed.statusOf(price));
        }

        private static String text(BigDecimal value) {
            return value == null ? null : value.toPlainString();
        }
    }

    /** @param demo true when the prices are invented; clients must then show a demo banner */
    record FeedStatus(
            boolean demo,
            String source,
            String attribution,
            Long delayMinutes,
            FreshnessStatus status,
            UnavailableReason unavailableReason,
            String message,
            boolean marketOpen,
            Instant pricesAsOf,
            Instant receivedAt) {

        static FeedStatus from(Feed feed) {
            var provider = feed.provider();
            var state = feed.state();
            return new FeedStatus(
                    provider != null && provider.synthetic(),
                    provider == null ? null : provider.name(),
                    provider == null ? null : provider.attribution(),
                    provider == null ? null : provider.declaredDelay().toMinutes(),
                    feed.status(),
                    feed.reason(),
                    message(feed),
                    feed.marketOpen(),
                    state == null ? null : state.pricesAsOf(),
                    state == null ? null : state.receivedAt());
        }

        private static String message(Feed feed) {
            String text = switch (feed.status()) {
                case CURRENT -> "Prices are up to date.";
                case DELAYED -> "Prices delayed by at least " + feed.provider().declaredDelay().toMinutes()
                        + " minutes.";
                case STALE -> "Prices are older than expected.";
                case UNAVAILABLE -> switch (feed.reason()) {
                    case PROVIDER_NOT_CONFIGURED -> "No stock price source is configured.";
                    case DISPLAY_RIGHTS_NOT_CONFIRMED -> "The right to show this source's prices is not confirmed.";
                    case NO_PRICES_RECEIVED -> "No prices have been received yet.";
                };
            };
            return feed.provider() != null && feed.provider().synthetic()
                    ? "Simulated data, not real market prices. " + text
                    : text;
        }
    }
}
