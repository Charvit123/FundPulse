package com.fundpulse.ingestion.adapter.upstox;

import static com.fundpulse.ingestion.adapter.upstox.UpstoxServer.candle;
import static com.fundpulse.ingestion.adapter.upstox.UpstoxServer.event;
import static com.fundpulse.ingestion.adapter.upstox.UpstoxServer.instrument;
import static com.fundpulse.ingestion.adapter.upstox.UpstoxServer.quote;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.fundpulse.ingestion.source.PriceConnectionException;
import com.fundpulse.ingestion.source.PriceSession;
import com.fundpulse.ingestion.source.PriceSourceException;
import com.fundpulse.marketdata.api.CorporateActionRecord;
import com.fundpulse.marketdata.api.CorporateActionRecord.Kind;
import com.fundpulse.marketdata.api.PriceRecord;
import com.fundpulse.marketdata.api.SecurityRecord;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class UpstoxPriceSourceTest {

    private static final String ONE = "INE000X01014";
    private static final String TWO = "INE000X01022";
    private static final Instant NOW = Instant.parse("2026-12-24T05:31:20Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 24);

    private UpstoxServer server;

    @BeforeEach
    void start() throws Exception {
        server = new UpstoxServer();
        server.instruments(instrument(ONE, "DEMOONE", "BL"), instrument(ONE, "DEMOONE", "EQ"),
                instrument(TWO, "DEMOTWO", "BE"), instrument("INE000X01036", "DEMOTHREE", "EQ"),
                "{\"segment\":\"NSE_FO\",\"instrument_type\":\"FUT\",\"instrument_key\":\"NSE_FO|1\"}");
    }

    @AfterEach
    void stop() {
        server.close();
    }

    @Test
    void asksOnlyAboutSharesThatFundsHold() {
        assertThat(session().securities(TODAY).securities())
                .extracting(SecurityRecord::token, SecurityRecord::symbol, SecurityRecord::series)
                .containsExactly(tuple("NSE_EQ|" + ONE, "DEMOONE", "EQ"),
                        tuple("NSE_EQ|" + TWO, "DEMOTWO", "BE"));
        assertThat(server.tokenSentForInstruments()).isFalse();
    }

    @Test
    void readsPricesOfTodayInWholePaise() {
        server.quotes(quote(ONE, "DEMOONE", "76.58999633789062", "75.5", "2026-12-24T05:30:58Z"),
                quote(TWO, "DEMOTWO", "10", "10", "2026-12-23T09:00:00Z"));
        PriceSession session = session();

        List<String> files = session.priceFiles(TODAY, NOW);
        List<PriceRecord> prices = session.read(TODAY, files.getFirst()).prices();

        assertThat(files).containsExactly("QUOTES 2026-12-24T05:31:00Z");
        assertThat(prices).singleElement().satisfies(price -> {
            assertThat(price.token()).isEqualTo("NSE_EQ|" + ONE);
            assertThat(price.lastPrice()).isEqualByComparingTo("76.59");
            assertThat(price.previousClose()).isEqualByComparingTo("75.50");
            assertThat(price.sourceTime()).isEqualTo("2026-12-24T05:30:58Z");
        });
        assertThat(server.requests()).anyMatch(request -> request.endsWith("NSE_EQ|" + ONE + ",NSE_EQ|" + TWO));
        assertThat(session.priceFiles(TODAY.minusDays(1), NOW)).isEmpty();
    }

    @Test
    void readsAllDailyPricesOfAStockWithOneRequest() {
        server.candles(ONE, candle("2026-12-23", "75.5"), candle("2026-12-22", "74"))
                .candles(TWO, candle("2026-12-23", "10"));
        PriceSession session = session();

        assertThat(session.dailyPrices(TODAY.minusDays(2)).orElseThrow().prices()).hasSize(1);
        assertThat(session.dailyPrices(TODAY.minusDays(1)).orElseThrow().prices()).hasSize(2);
        assertThat(session.dailyPrices(TODAY)).isEmpty();
        assertThat(server.requests()).filteredOn(request -> request.contains("historical-candle"))
                .hasSize(2).allMatch(request -> request.endsWith("/days/1/2026-12-24/2026-12-22"));
    }

    @Test
    void readsCorporateActionsAndMarksWhatItCannotRead() {
        server.events(ONE, event("Dividend", "4 Aug 2026"), event("Split", "24 Dec 2026"),
                        event("Buyback", "14 Dec 2026"), event("Bonus", "soon"))
                .refuse("/fundamentals/" + TWO, 404);

        assertThat(session().corporateActions().orElseThrow())
                .extracting(CorporateActionRecord::isin, CorporateActionRecord::exDate, CorporateActionRecord::kind)
                .containsExactly(tuple(ONE, LocalDate.of(2026, 8, 4), Kind.DIVIDEND),
                        tuple(ONE, TODAY, Kind.SPLIT),
                        tuple(ONE, LocalDate.of(2026, 12, 14), Kind.OTHER),
                        tuple(ONE, null, Kind.UNREADABLE),
                        tuple(TWO, null, Kind.UNREADABLE));
    }

    @Test
    void explainsARefusedTokenWithoutRepeatingIt() {
        PriceSession session = session();
        server.refuse("/v3/market-quote", 401);
        assertThatThrownBy(() -> session.read(TODAY, "QUOTES")).isInstanceOf(PriceSourceException.class)
                .hasMessageContaining("FUNDPULSE_UPSTOX_TOKEN").hasMessageNotContaining(UpstoxServer.TOKEN);
        assertThat(settings("https://example.invalid", UpstoxServer.TOKEN).toString())
                .doesNotContain(UpstoxServer.TOKEN);
    }

    @Test
    void tellsALimitFromALostConnection() {
        PriceSession session = session();
        server.refuse("/v3/market-quote", 429);
        assertThatThrownBy(() -> session.read(TODAY, "QUOTES")).isNotInstanceOf(PriceConnectionException.class)
                .hasMessageContaining("limit");
        server.refuse("/v3/market-quote", 503);
        assertThatThrownBy(() -> session.read(TODAY, "QUOTES")).isInstanceOf(PriceConnectionException.class);
    }

    @Test
    void saysWhenNoFundIsStoredYet() {
        assertThatThrownBy(() -> source().open(Set.of()).securities(TODAY))
                .hasMessageContaining("No portfolio of a fund is stored yet");
        assertThat(server.requests()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "REPLACE_WITH_UPSTOX_ANALYTICS_TOKEN"})
    void needsAToken(String token) {
        assertThat(settings("https://api.upstox.com", token).isTokenSet()).isFalse();
    }

    @Test
    void sendsTheTokenOnlyOverHttps() {
        assertThat(settings("http://api.upstox.com", "x").isSecure()).isFalse();
        assertThat(settings("https://api.upstox.com", "x").isSecure()).isTrue();
    }

    private PriceSession session() {
        return source().open(Set.of(ONE, TWO));
    }

    private UpstoxPriceSource source() {
        return new UpstoxPriceSource(settings(server.url(), UpstoxServer.TOKEN), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private UpstoxSettings settings(String url, String token) {
        return new UpstoxSettings(URI.create(url), URI.create(server.instrumentsUrl()), token, Duration.ofSeconds(5),
                Duration.ZERO);
    }
}
