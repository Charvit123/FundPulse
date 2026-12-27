package com.fundpulse.ingestion.adapter.upstox;

import com.fundpulse.ingestion.source.PriceConnectionException;
import com.fundpulse.ingestion.source.PriceSession;
import com.fundpulse.ingestion.source.PriceSource;
import com.fundpulse.ingestion.source.PriceSourceException;
import com.fundpulse.marketdata.api.CorporateActionRecord;
import com.fundpulse.marketdata.api.CorporateActionRecord.Kind;
import com.fundpulse.marketdata.api.DailyPriceRecord;
import com.fundpulse.marketdata.api.PriceRecord;
import com.fundpulse.marketdata.api.SecurityRecord;
import com.fundpulse.shared.api.MarketTime;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpClient.Redirect;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.MappingIterator;
import tools.jackson.databind.json.JsonMapper;

/**
 * Upstox market data as documented at https://upstox.com/developer/api-documentation on 27 December 2026. It reads
 * quotes, daily candles and corporate actions of single stocks, and nothing about an account. Orders, holdings and
 * funds have other addresses, which this class must never call.
 */
@Component
@ConditionalOnProperty(name = "fundpulse.market-data.provider", havingValue = "UPSTOX")
class UpstoxPriceSource implements PriceSource {

    private static final Logger log = LoggerFactory.getLogger(UpstoxPriceSource.class);

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    /** Upstox allows 500, but their names would make a very long address. */
    private static final int QUOTES_PER_REQUEST = 100;
    /** Upstox sends prices such as 76.58999633789062. No share is quoted in less than a paisa. */
    private static final int PRICE_DECIMALS = 2;
    private static final DateTimeFormatter EVENT_DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private final UpstoxSettings settings;
    private final Clock clock;
    private final JsonMapper json = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();
    /** Redirects are not followed, so that the token goes only to the configured address. */
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(Redirect.NEVER)
            .build();
    /** The list changes once a day. */
    private volatile Listed listed;
    private long nextRequestNanos = System.nanoTime();

    UpstoxPriceSource(UpstoxSettings settings, Clock clock) {
        this.settings = settings;
        this.clock = clock;
    }

    @Override
    public String providerCode() {
        return "UPSTOX";
    }

    @Override
    public PriceSession open(Set<String> isins) {
        return new Session(isins);
    }

    /** @param byIsin every share that NSE lists */
    private record Listed(LocalDate day, Map<String, SecurityRecord> byIsin) {
    }

    private final class Session implements PriceSession {

        private final Set<String> isins;
        private List<SecurityRecord> stocks;
        /** Daily prices by day, once read, from this day on. */
        private Map<LocalDate, List<DailyPriceRecord>> daily;
        private LocalDate dailyFrom;

        private Session(Set<String> isins) {
            this.isins = isins;
        }

        @Override
        public SecurityList securities(LocalDate date) {
            if (isins.isEmpty()) {
                throw new PriceSourceException(
                        "No portfolio of a fund is stored yet, so there are no stocks to ask Upstox for.");
            }
            return new SecurityList(date, stocks());
        }

        private List<SecurityRecord> stocks() {
            if (stocks == null) {
                Map<String, SecurityRecord> all = listed();
                stocks = isins.stream().sorted().map(all::get).filter(Objects::nonNull).toList();
            }
            return stocks;
        }

        /** One "file" per run, named after the minute of the request. */
        @Override
        public List<String> priceFiles(LocalDate tradeDate, Instant now) {
            return MarketTime.dateOf(now).equals(tradeDate)
                    ? List.of("QUOTES " + Instant.ofEpochSecond(now.getEpochSecond() / 60 * 60)) : List.of();
        }

        @Override
        public PriceFile read(LocalDate tradeDate, String fileName) {
            List<PriceRecord> prices = new ArrayList<>();
            for (int first = 0; first < stocks().size(); first += QUOTES_PER_REQUEST) {
                List<String> keys = stocks().subList(first, Math.min(first + QUOTES_PER_REQUEST, stocks().size()))
                        .stream().map(SecurityRecord::token).toList();
                JsonNode data = data(get("/v3/market-quote/quotes?instrument_key=" + encode(String.join(",", keys))));
                for (JsonNode quote : data) {
                    PriceRecord price = price(quote);
                    // A stock that has not traded today keeps the price of an earlier day, which is not one of today.
                    if (price != null && MarketTime.dateOf(price.sourceTime()).equals(tradeDate)) {
                        prices.add(price);
                    }
                }
            }
            return new PriceFile(null, prices);
        }

        @Override
        public Optional<DailyFile> dailyPrices(LocalDate tradeDate) {
            if (daily == null || tradeDate.isBefore(dailyFrom)) {
                daily = readDaily(tradeDate, MarketTime.dateOf(clock.instant()));
                dailyFrom = tradeDate;
            }
            return Optional.ofNullable(daily.get(tradeDate))
                    .map(prices -> new DailyFile("CANDLES " + tradeDate, null, prices));
        }

        /** One request gives all days of a stock, so all days are read at once. */
        private Map<LocalDate, List<DailyPriceRecord>> readDaily(LocalDate from, LocalDate to) {
            Map<LocalDate, List<DailyPriceRecord>> days = new HashMap<>();
            for (SecurityRecord stock : stocks()) {
                JsonNode candles;
                try {
                    candles = data(get("/v3/historical-candle/" + encode(stock.token()) + "/days/1/" + to + "/"
                            + from)).path("candles");
                } catch (UnusableAnswer e) {
                    log.warn("No daily prices of {}: {}", stock.symbol(), e.getMessage());
                    continue;
                }
                for (JsonNode candle : candles) {
                    days.computeIfAbsent(dayOf(candle), day -> new ArrayList<>()).add(new DailyPriceRecord(
                            stock.symbol(), stock.series(), rupees(candle.path(1)), rupees(candle.path(2)),
                            rupees(candle.path(3)), required(rupees(candle.path(4))), null,
                            candle.path(5).isNumber() ? candle.path(5).longValue() : null));
                }
            }
            return days;
        }

        @Override
        public Optional<List<CorporateActionRecord>> corporateActions() {
            List<CorporateActionRecord> actions = new ArrayList<>();
            stocks().forEach(stock -> actions.addAll(corporateActionsOf(stock.isin())));
            return Optional.of(actions);
        }

        @Override
        public void close() {
            // Each request stands alone.
        }
    }

    private Map<String, SecurityRecord> listed() {
        LocalDate today = MarketTime.dateOf(clock.instant());
        Listed known = listed;
        if (known == null || !known.day().equals(today)) {
            known = new Listed(today, readListed());
            listed = known;
        }
        return known.byIsin();
    }

    /** The file also has all options and futures, so it is read piece by piece. */
    private Map<String, SecurityRecord> readListed() {
        HttpRequest request = HttpRequest.newBuilder(settings.instrumentsUrl()).timeout(settings.timeout()).GET()
                .build();
        HttpResponse<InputStream> response = send(request, BodyHandlers.ofInputStream());
        Map<String, SecurityRecord> shares = new HashMap<>();
        try (InputStream body = response.body()) {
            if (response.statusCode() != 200) {
                throw new PriceSourceException(
                        "Upstox answered " + response.statusCode() + " for its list of stocks.");
            }
            try (MappingIterator<JsonNode> entries =
                    json.readerFor(JsonNode.class).readValues(new GZIPInputStream(body))) {
                while (entries.hasNext()) {
                    JsonNode entry = entries.next();
                    if (!"NSE_EQ".equals(text(entry, "segment")) || text(entry, "isin") == null) {
                        continue;
                    }
                    SecurityRecord share = new SecurityRecord(text(entry, "instrument_key"),
                            text(entry, "trading_symbol"), text(entry, "instrument_type"), text(entry, "name"),
                            text(entry, "isin"));
                    if (share.token() == null || share.symbol() == null || share.series() == null) {
                        throw new PriceSourceException("Upstox's list of stocks has another layout than expected.");
                    }
                    // Normal trading, if a share is in several series.
                    shares.merge(share.isin(), share, (one, other) -> "EQ".equals(other.series()) ? other : one);
                }
            }
        } catch (JacksonException e) {
            throw new PriceSourceException("Upstox's list of stocks cannot be read.", e);
        } catch (IOException e) {
            throw new PriceConnectionException("The connection to Upstox was lost.", e);
        }
        return shares;
    }

    /** Null for a stock that never traded. */
    private static PriceRecord price(JsonNode quote) {
        String key = text(quote, "instrument_token");
        long tradedAt = quote.path("last_trade_time").asLong(0);
        BigDecimal last = rupees(quote.path("last_price"));
        if (key == null) {
            throw new PriceSourceException("Upstox's answer has a price without its stock.");
        }
        if (tradedAt <= 0 || last == null) {
            return null;
        }
        BigDecimal previousClose = rupees(quote.path("prev_close_price"));
        return new PriceRecord(key, Instant.ofEpochMilli(tradedAt), last,
                previousClose == null || previousClose.signum() <= 0 ? null : previousClose,
                quote.path("volume").isNumber() ? quote.path("volume").longValue() : null);
    }

    /** An answer about one stock that cannot be used concerns only that stock. */
    private List<CorporateActionRecord> corporateActionsOf(String isin) {
        try {
            List<CorporateActionRecord> actions = new ArrayList<>();
            JsonNode events = data(get("/v2/fundamentals/" + isin + "/corporate-actions"));
            if (!events.isArray()) {
                return List.of(new CorporateActionRecord(isin, null, Kind.UNREADABLE, "No list of events"));
            }
            for (JsonNode event : events) {
                String name = Objects.requireNonNullElse(text(event, "name"), "No name");
                String date = text(event, "expiry_date");
                try {
                    actions.add(new CorporateActionRecord(isin,
                            LocalDate.parse(Objects.requireNonNullElse(date, ""), EVENT_DATE), kind(name), name));
                } catch (DateTimeException e) {
                    actions.add(new CorporateActionRecord(isin, null, Kind.UNREADABLE, name + ", date " + date));
                }
            }
            return actions;
        } catch (UnusableAnswer e) {
            return List.of(new CorporateActionRecord(isin, null, Kind.UNREADABLE, e.getMessage()));
        }
    }

    private static Kind kind(String name) {
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "dividend" -> Kind.DIVIDEND;
            case "split" -> Kind.SPLIT;
            case "bonus" -> Kind.BONUS;
            case "rights" -> Kind.RIGHTS;
            default -> Kind.OTHER;
        };
    }

    private JsonNode get(String path) {
        waitForTurn();
        HttpRequest request = HttpRequest.newBuilder(URI.create(settings.url() + path)).timeout(settings.timeout())
                .header("Accept", "application/json").header("Authorization", "Bearer " + settings.token()).GET()
                .build();
        HttpResponse<byte[]> response = send(request, BodyHandlers.ofByteArray());
        int status = response.statusCode();
        if (status == 401 || status == 403) {
            throw new PriceSourceException("Upstox refused the token. Check FUNDPULSE_UPSTOX_TOKEN, and whether it "
                    + "has expired.");
        }
        if (status == 429) {
            throw new PriceSourceException("Upstox's request limit is reached. A later run tries again.");
        }
        if (status >= 500) {
            throw new PriceConnectionException("Upstox answered " + status + ".", null);
        }
        if (status != 200) {
            throw new UnusableAnswer("Upstox answered " + status + ".", null);
        }
        try {
            return json.readTree(response.body());
        } catch (JacksonException e) {
            throw new UnusableAnswer("Upstox's answer is not valid JSON.", e);
        }
    }

    private <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> handler) {
        try {
            return http.send(request, handler);
        } catch (IOException e) {
            throw new PriceConnectionException("Upstox did not answer.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PriceSourceException("Interrupted while waiting for Upstox.", e);
        }
    }

    /** Both price jobs share one limit. */
    private synchronized void waitForTurn() {
        long wait = nextRequestNanos - System.nanoTime();
        if (wait > 0) {
            try {
                Thread.sleep(Duration.ofNanos(wait));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new PriceSourceException("Interrupted while waiting for Upstox.", e);
            }
        }
        nextRequestNanos = System.nanoTime() + settings.requestGap().toNanos();
    }

    private static JsonNode data(JsonNode answer) {
        JsonNode data = answer.path("data");
        if (!"success".equals(text(answer, "status")) || !data.isContainer()) {
            throw new UnusableAnswer("Upstox's answer has no data.", null);
        }
        return data;
    }

    private static LocalDate dayOf(JsonNode candle) {
        try {
            return OffsetDateTime.parse(candle.path(0).asString("")).toLocalDate();
        } catch (DateTimeException e) {
            throw new PriceSourceException("Upstox's daily prices have a date that cannot be read.", e);
        }
    }

    private static BigDecimal rupees(JsonNode value) {
        return value.isNumber() ? value.decimalValue().setScale(PRICE_DECIMALS, RoundingMode.HALF_EVEN) : null;
    }

    private static BigDecimal required(BigDecimal close) {
        if (close == null) {
            throw new PriceSourceException("Upstox's daily prices have no close.");
        }
        return close;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isString() && !value.stringValue().isBlank() ? value.stringValue().strip() : null;
    }

    private static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
    }

    /** The answer to one request cannot be used. Others may still work. */
    private static final class UnusableAnswer extends PriceSourceException {

        private UnusableAnswer(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
