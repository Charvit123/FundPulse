package com.fundpulse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fundpulse.ingestion.domain.PriceIngestion;
import com.fundpulse.ingestion.api.StockPriceJobs.Result;
import java.time.Clock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Thursday 24 December 2026 is a trading day. 05:30 UTC is 11:00 IST. */
@SpringBootTest(properties = "fundpulse.market-data.provider=SYNTHETIC")
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import({TestDatabase.class, SyntheticPricesIntegrationTest.FixedTime.class})
class SyntheticPricesIntegrationTest {

    private static final String ELEVEN_AM = "2026-12-24T05:30:20Z";

    @Autowired
    PriceIngestion ingestion;
    @Autowired
    MutableClock clock;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    MockMvc mvc;

    @BeforeEach
    void start() {
        clock.set(ELEVEN_AM);
        clean();
    }

    @AfterEach
    void clean() {
        jdbc.sql("TRUNCATE stock_price, ingested_file, ingestion_run, security, price_feed_state CASCADE").update();
    }

    @Test
    void servesStoredPricesLabelledAsSimulatedAndDelayed() throws Exception {
        assertThat(ingestion.run()).isEqualTo(Result.SUCCEEDED);

        mvc.perform(get("/api/v1/market-data/prices").param("symbols", "DEMOBANK"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.data[0].symbol").value("DEMOBANK"))
                .andExpect(jsonPath("$.data[0].lastPrice").isString())
                .andExpect(jsonPath("$.data[0].previousClose").value("1650.0000"))
                .andExpect(jsonPath("$.data[0].previousCloseSource").value("WITH_PRICE"))
                .andExpect(jsonPath("$.data[0].priceAt").value("2026-12-24T05:15:00Z"))
                .andExpect(jsonPath("$.data[0].status").value("DELAYED"))
                .andExpect(jsonPath("$.feed.demo").value(true))
                .andExpect(jsonPath("$.feed.delayMinutes").value(15))
                .andExpect(jsonPath("$.feed.marketOpen").value(true))
                .andExpect(jsonPath("$.feed.message").value(
                        "Simulated data, not real market prices. Prices delayed by at least 15 minutes."));
    }

    @Test
    void repeatingARunAddsNothing() {
        ingestion.run();
        ingestion.run();

        assertThat(count("stock_price")).isEqualTo(8);
        assertThat(count("ingested_file")).isEqualTo(1);
    }

    @Test
    void keepsOnlyTheNewestPriceOfEachFiveMinutes() {
        ingestion.run();
        clock.set("2026-12-24T05:32:20Z");
        ingestion.run();
        assertThat(count("stock_price")).isEqualTo(8);
        assertThat(jdbc.sql("SELECT DISTINCT source_time FROM stock_price").query(java.sql.Timestamp.class).single()
                .toInstant()).isEqualTo("2026-12-24T05:17:00Z");

        clock.set("2026-12-24T05:35:20Z");
        ingestion.run();
        assertThat(count("stock_price")).isEqualTo(16);
    }

    @Test
    void labelsPricesStaleWhenTheFeedStops() throws Exception {
        ingestion.run();
        clock.set("2026-12-24T06:00:00Z");

        mvc.perform(get("/api/v1/market-data/status"))
                .andExpect(jsonPath("$.status").value("STALE"));
        mvc.perform(get("/api/v1/market-data/prices"))
                .andExpect(jsonPath("$.data[0].status").value("STALE"));
    }

    @Test
    void doesNothingWhileAnotherRunHoldsTheLeaseAndRecoversAfterItExpires() {
        jdbc.sql("""
                INSERT INTO ingestion_run (job, provider_code, status, started_at, lease_until)
                VALUES ('STOCK_PRICES', 'SYNTHETIC', 'RUNNING', '2026-12-24T05:25Z', '2026-12-24T05:35Z')
                """).update();
        assertThat(ingestion.run()).isEqualTo(Result.ALREADY_RUNNING);

        clock.set("2026-12-24T05:35:20Z");
        assertThat(ingestion.run()).isEqualTo(Result.SUCCEEDED);
        assertThat(jdbc.sql("SELECT message FROM ingestion_run ORDER BY id LIMIT 1").query(String.class).single())
                .isEqualTo("Lease expired");
    }

    @Test
    void fetchesOnlyInMarketHoursPlusTheDelay() {
        clock.set("2026-12-24T03:55:00Z"); // 09:25 IST: open, but no delayed price exists yet
        assertThat(ingestion.run()).isEqualTo(Result.MARKET_CLOSED);
        clock.set("2026-12-24T04:00:00Z"); // 09:30
        assertThat(ingestion.run()).isEqualTo(Result.SUCCEEDED);
        clock.set("2026-12-24T11:00:00Z"); // 16:30
        assertThat(ingestion.run()).isEqualTo(Result.MARKET_CLOSED);
        clock.set("2026-12-25T05:30:00Z"); // Christmas
        assertThat(ingestion.run()).isEqualTo(Result.MARKET_CLOSED);
        clock.set("2026-12-26T05:30:00Z"); // Saturday
        assertThat(ingestion.run()).isEqualTo(Result.MARKET_CLOSED);
    }

    @Test
    void saysSoWhenNothingHasBeenReceived() throws Exception {
        mvc.perform(get("/api/v1/market-data/prices"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty())
                .andExpect(jsonPath("$.feed.status").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.feed.unavailableReason").value("NO_PRICES_RECEIVED"));
    }

    @Test
    void marksAStockThatStoppedTradingAsStaleWhileTheFeedWorks() throws Exception {
        ingestion.run();
        jdbc.sql("""
                UPDATE stock_price SET source_time = source_time - INTERVAL '31 minutes'
                WHERE security_id = (SELECT id FROM security WHERE symbol = 'DEMOBANK')
                """).update();
        jdbc.sql("""
                UPDATE stock_price SET source_time = source_time - INTERVAL '30 minutes'
                WHERE security_id = (SELECT id FROM security WHERE symbol = 'DEMOAUTO')
                """).update();

        mvc.perform(get("/api/v1/market-data/prices").param("symbols", "DEMOBANK,DEMOAUTO"))
                .andExpect(jsonPath("$.feed.status").value("DELAYED"))
                .andExpect(jsonPath("$.data[0].symbol").value("DEMOAUTO"))
                .andExpect(jsonPath("$.data[0].status").value("DELAYED"))
                .andExpect(jsonPath("$.data[1].status").value("STALE"));
    }

    @Test
    void validatesInput() throws Exception {
        mvc.perform(get("/api/v1/market-data/prices").param("size", "101")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/market-data/prices").param("symbols", "a';--")).andExpect(status().isBadRequest());
    }

    @Test
    void exposesOnlyPublicReads() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
        mvc.perform(post("/api/v1/market-data/prices")).andExpect(status().isForbidden());
        mvc.perform(get("/actuator/env")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/runs")).andExpect(status().isUnauthorized());
    }

    private long count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single();
    }

    @TestConfiguration
    static class FixedTime {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(ELEVEN_AM);
        }
    }
}
