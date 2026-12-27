package com.fundpulse;

import static com.fundpulse.ingestion.adapter.nse.NseFiles.file;
import static com.fundpulse.ingestion.adapter.nse.NseFiles.gzip;
import static com.fundpulse.ingestion.adapter.nse.NseFiles.price;
import static com.fundpulse.ingestion.adapter.nse.NseFiles.security;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.fundpulse.ingestion.adapter.nse.NseServer;
import com.fundpulse.ingestion.domain.PriceIngestion;
import com.fundpulse.ingestion.api.StockPriceJobs.Result;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** The NSE path from SFTP to the API, with invented files on a local server. */
@SpringBootTest(properties = "fundpulse.market-data.provider=NSE_SNAPSHOT15")
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import({TestDatabase.class, SyntheticPricesIntegrationTest.FixedTime.class})
class NsePricesIntegrationTest {

    private static final String DATA = "CM30/DATA/December242026/";

    @TempDir
    static Path directory;
    private static NseServer server;

    @Autowired
    PriceIngestion ingestion;
    @Autowired
    MutableClock clock;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    MockMvc mvc;

    @DynamicPropertySource
    static void nse(DynamicPropertyRegistry registry) throws Exception {
        server = new NseServer(directory);
        server.put("CM30/SECURITY/December232026/Securities.dat",
                file(security(1, "ABC", "EQ", "ABC LTD"), security(2, "XYZ", "EQ", "XYZ LTD")));
        registry.add("fundpulse.nse-snapshot.hosts", () -> "127.0.0.1");
        registry.add("fundpulse.nse-snapshot.port", server::port);
        registry.add("fundpulse.nse-snapshot.username", () -> "subscriber");
        registry.add("fundpulse.nse-snapshot.private-key-file", server::privateKey);
        registry.add("fundpulse.nse-snapshot.known-hosts-file", server::knownHosts);
    }

    @AfterAll
    static void stop() throws Exception {
        server.close();
    }

    @BeforeEach
    void reset() {
        clock.set("2026-12-24T05:30:20Z");
        clean();
        rights(true, true);
    }

    @AfterEach
    void end() {
        rights(false, false);
        clean();
    }

    /** Other test classes use the same database, and their order differs between computers. */
    private void clean() {
        jdbc.sql("TRUNCATE stock_price, ingested_file, ingestion_run, security, price_feed_state CASCADE").update();
    }

    @Test
    void fetchesNothingUntilTheRightToStoreIsConfirmed() {
        rights(false, false);

        assertThat(ingestion.run()).isEqualTo(Result.NOT_PERMITTED);
    }

    @Test
    void readsEveryMissedFileSoThatAStockWhichTradedEarlierKeepsItsPrice() throws Exception {
        server.put(DATA + "1.mkt.gz", gzip(file(
                price(1, "2026-12-24T10:43", 10_000, 5), price(2, "2026-12-24T10:43", 0, 0))));
        server.put(DATA + "2.mkt.gz", gzip(price(2, "2026-12-24T10:44", 20_050, 5)));

        assertThat(ingestion.run()).isEqualTo(Result.SUCCEEDED);

        mvc.perform(get("/api/v1/market-data/prices"))
                .andExpect(jsonPath("$.data[0].symbol").value("ABC"))
                .andExpect(jsonPath("$.data[0].lastPrice").value("100.0000"))
                .andExpect(jsonPath("$.data[0].previousClose").isEmpty())
                .andExpect(jsonPath("$.data[0].changePercent").isEmpty())
                .andExpect(jsonPath("$.data[1].lastPrice").value("200.5000"))
                .andExpect(jsonPath("$.feed.demo").value(false))
                .andExpect(jsonPath("$.feed.pricesAsOf").value("2026-12-24T05:14:00Z"));
        assertThat(jdbc.sql("SELECT records_rejected FROM ingestion_run").query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    void retriesADamagedFileAndRefusesPricesNewerThanTheDelayAllows() throws Exception {
        server.put(DATA + "1.mkt.gz", new byte[] {1, 2, 3});
        server.put(DATA + "2.mkt.gz", gzip(price(1, "2026-12-24T11:00", 10_000, 5)));
        assertThat(ingestion.run()).isEqualTo(Result.PARTIAL);
        assertThat(jdbc.sql("SELECT count(*) FROM stock_price").query(Long.class).single()).isZero();

        server.put(DATA + "1.mkt.gz", gzip(price(1, "2026-12-24T10:43", 10_000, 5)));
        server.put(DATA + "2.mkt.gz", gzip(price(1, "2026-12-24T10:44", 10_100, 5)));
        assertThat(ingestion.run()).isEqualTo(Result.SUCCEEDED);
    }

    @Test
    void hidesStoredPricesWhenTheRightToDisplayThemIsWithdrawn() throws Exception {
        server.put(DATA + "1.mkt.gz", gzip(price(1, "2026-12-24T10:43", 10_000, 5)));
        ingestion.run();
        rights(true, false);

        mvc.perform(get("/api/v1/market-data/prices"))
                .andExpect(jsonPath("$.data").isEmpty())
                .andExpect(jsonPath("$.feed.unavailableReason").value("DISPLAY_RIGHTS_NOT_CONFIRMED"));
    }

    private void rights(boolean store, boolean display) {
        jdbc.sql("""
                UPDATE data_provider SET can_store = :store, can_display = :display, evidence_url = 'test',
                    reviewed_by = 'test', reviewed_on = '2026-12-24' WHERE code = 'NSE_SNAPSHOT15'
                """).param("store", store).param("display", display).update();
    }
}
