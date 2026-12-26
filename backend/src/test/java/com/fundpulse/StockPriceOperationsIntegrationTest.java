package com.fundpulse;

import static com.fundpulse.ingestion.adapter.nse.NseFiles.daily;
import static com.fundpulse.ingestion.adapter.nse.NseFiles.file;
import static com.fundpulse.ingestion.adapter.nse.NseFiles.gzip;
import static com.fundpulse.ingestion.adapter.nse.NseFiles.price;
import static com.fundpulse.ingestion.adapter.nse.NseFiles.security;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fundpulse.ingestion.adapter.nse.NseServer;
import com.fundpulse.ingestion.api.StockPriceJobs.Result;
import com.fundpulse.ingestion.api.StockPriceJobs.Run;
import com.fundpulse.ingestion.domain.DailyPriceIngestion;
import com.fundpulse.ingestion.domain.PriceIngestion;
import com.fundpulse.marketdata.api.SecurityLookup;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

/**
 * End-of-day prices, ISINs and operator controls over a real connection to a local server. Files, companies and
 * ISINs are invented. Thursday 24 December 2026 is a trading day, and 7 December is the first one in the calendar.
 */
@SpringBootTest(properties = {
        "fundpulse.market-data.provider=NSE_SNAPSHOT15",
        "fundpulse.nse-snapshot.retry-delay=PT0.001S",
        "fundpulse.nse-snapshot.request-gap=PT0S",
        "fundpulse.admin.token=" + StockPriceOperationsIntegrationTest.TOKEN})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import({TestDatabase.class, SyntheticPricesIntegrationTest.FixedTime.class})
class StockPriceOperationsIntegrationTest {

    static final String TOKEN = "only-for-tests-0123456789-0123456789";
    private static final String ADMIN = "/api/v1/admin/stock-prices";
    private static final String PRICES = "/api/v1/market-data/prices";
    private static final String ELEVEN_AM = "2026-12-24T05:30:20Z";
    private static final String EVENING = "2026-12-24T11:45:00Z"; // 17:15 IST

    @TempDir
    static Path directory;
    private static NseServer server;

    @Autowired
    PriceIngestion prices;
    @Autowired
    DailyPriceIngestion dailyPrices;
    @Autowired
    SecurityLookup lookup;
    @Autowired
    MutableClock clock;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    MockMvc mvc;

    @DynamicPropertySource
    static void nse(DynamicPropertyRegistry registry) throws Exception {
        server = new NseServer(directory);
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
    void start() throws Exception {
        clean(); // Another test class can have left rows behind. The order of the classes differs between computers.
        clock.set(ELEVEN_AM);
        server.removeFiles();
        securities("December232026", security(1, "ABC", "EQ", "ABC LTD"), security(2, "XYZ", "EQ", "XYZ LTD"));
        jdbc.sql("""
                INSERT INTO data_provider (code, name, synthetic, can_store, can_display, evidence_url, reviewed_by,
                                           reviewed_on)
                VALUES ('TEST_ISINS', 'ISINs (test)', FALSE, TRUE, TRUE, 'test', 'test', '2026-12-24'),
                       ('INVENTED_ISINS', 'Invented ISINs (test)', TRUE, TRUE, TRUE, NULL, NULL, NULL)
                """).update();
        jdbc.sql("""
                UPDATE data_provider SET can_store = TRUE, can_display = TRUE, evidence_url = 'test',
                    reviewed_by = 'test', reviewed_on = '2026-12-24' WHERE code = 'NSE_SNAPSHOT15'
                """).update();
    }

    @AfterEach
    void clean() {
        jdbc.sql("TRUNCATE stock_price, stock_daily_price, security_isin, rejected_price, ingestion_pause, ingested_file, "
                + "ingestion_run, security, price_feed_state CASCADE").update();
        jdbc.sql("DELETE FROM data_provider WHERE code IN ('TEST_ISINS', 'INVENTED_ISINS')").update();
        jdbc.sql("""
                UPDATE data_provider SET can_store = FALSE, can_display = FALSE, rights_end_on = NULL
                WHERE code = 'NSE_SNAPSHOT15'
                """).update();
    }

    @Test
    void theCloseOfTheSessionBeforeGivesNsePricesAChange() throws Exception {
        endOfDay("2026-12-23", daily("ABC", "EQ", "101.00", "99.00", "99.50", "100.00", "98.00", 10),
                daily("XYZ", "EQ", "401.00", "399.00", "400.00", "400.00", "398.00", 10));
        endOfDay("2026-12-22", daily("ABC", "EQ", "98.50", "97.00", "97.50", "98.00", "97.00", 10));
        operator(post(ADMIN + "/daily-runs").param("from", "2026-12-22").param("to", "2026-12-23"))
                .andExpect(jsonPath("$.result").value("SUCCEEDED"))
                .andExpect(jsonPath("$.files").value(2))
                .andExpect(jsonPath("$.accepted").value(3));
        prices(1, price(1, "2026-12-24T10:43", 10_150, 5), price(2, "2026-12-24T10:43", 20_000, 5));
        prices.run();

        mvc.perform(get(PRICES))
                .andExpect(jsonPath("$.data[0].previousClose").value("100.0000"))
                .andExpect(jsonPath("$.data[0].previousCloseSource").value("END_OF_DAY"))
                .andExpect(jsonPath("$.data[0].changePercent").value("1.5000"))
                .andExpect(jsonPath("$.data[0].changeUnavailableReason").value(nullValue()))
                // Half the price looks like a split, so no change is claimed.
                .andExpect(jsonPath("$.data[1].previousClose").value("400.0000"))
                .andExpect(jsonPath("$.data[1].changePercent").value(nullValue()))
                .andExpect(jsonPath("$.data[1].changeUnavailableReason").value("POSSIBLE_CORPORATE_ACTION"));

        jdbc.sql("DELETE FROM stock_daily_price WHERE trade_date = '2026-12-23'").update();
        mvc.perform(get(PRICES))
                .andExpect(jsonPath("$.data[0].previousClose").value(nullValue()))
                .andExpect(jsonPath("$.data[0].changeUnavailableReason").value("NO_PREVIOUS_CLOSE"));
    }

    @Test
    void theScheduleFillsInMissedDaysAndWaitsForTodaysFile() throws Exception {
        clock.set(EVENING);
        // The latest seven sessions, without the file of the 17th and before today's is published.
        for (String day : List.of("2026-12-16", "2026-12-18", "2026-12-21", "2026-12-22", "2026-12-23")) {
            endOfDay(day, daily("ABC", "EQ", "2.00", "1.00", "1.00", "2.00", "1.00", 5));
        }
        endOfDay("2026-12-15", daily("ABC", "EQ", "2.00", "1.00", "1.00", "2.00", "1.00", 5));

        Run run = dailyPrices.run();
        assertThat(run.result()).isEqualTo(Result.PARTIAL);
        assertThat(run.files()).isEqualTo(5);
        assertThat(run.message()).isEqualTo("END_OF_DAY 2026-12-17: The provider has no end-of-day prices for this day. "
                + "The end-of-day prices of 2026-12-24 are not published yet.");

        endOfDay("2026-12-17", daily("ABC", "EQ", "2.00", "1.00", "1.00", "2.00", "1.00", 5));
        endOfDay("2026-12-24", daily("ABC", "EQ", "2.00", "1.00", "1.00", "2.00", "1.00", 5));
        assertThat(dailyPrices.run()).extracting(Run::result, Run::files).containsExactly(Result.SUCCEEDED, 2);
        assertThat(count("stock_daily_price")).isEqualTo(7);
        // Nothing is missing any more, so the provider is left alone.
        assertThat(dailyPrices.run().result()).isEqualTo(Result.MARKET_CLOSED);
    }

    @Test
    void readingADayAgainReplacesChangedPricesWithoutDuplicates() throws Exception {
        endOfDay("2026-12-23", daily("ABC", "EQ", "101.00", "99.00", "99.50", "100.00", "98.00", 10));
        dailyRun("2026-12-23");
        endOfDay("2026-12-23", daily("ABC", "EQ", "101.00", "99.00", "99.50", "100.50", "98.00", 10));
        dailyRun("2026-12-23").andExpect(jsonPath("$.result").value("SUCCEEDED"));

        assertThat(jdbc.sql("SELECT close_price::TEXT FROM stock_daily_price").query(String.class).list())
                .containsExactly("100.5000");
        assertThat(count("ingested_file")).isEqualTo(1);
    }

    @Test
    void recordsPricesThatCannotBeUsed() throws Exception {
        endOfDay("2026-12-23", daily("ABC", "EQ", "101.00", "99.00", "99.50", "100.00", "98.00", 10),
                daily("ABC", "EQ", "101.00", "99.00", "99.50", "100.00", "98.00", 10),
                daily("XYZ", "EQ", "99.00", "101.00", "99.50", "100.00", "98.00", 10),
                daily("NEW", "EQ", "2.00", "1.00", "1.00", "2.00", "1.00", 5));

        dailyRun("2026-12-23").andExpect(jsonPath("$.accepted").value(1)).andExpect(jsonPath("$.rejected").value(3));
        assertThat(jdbc.sql("SELECT record_key || ' ' || reason FROM rejected_price ORDER BY 1").query(String.class).list())
                .containsExactly("ABC/EQ DUPLICATE", "NEW/EQ UNKNOWN_SECURITY", "XYZ/EQ INCONSISTENT_RANGE");
    }

    @Test
    void goesOnWithTheRemainingFilesAfterTheConnectionIsLost() throws Exception {
        for (int number = 10; number < 40; number++) {
            prices(number, price(1, "2026-12-24T10:" + number, 10_000, 5));
        }
        Thread cutter = Thread.ofPlatform().start(() -> {
            while (count("ingested_file") == 0) {
                Thread.onSpinWait();
            }
            server.dropConnections();
        });

        assertThat(prices.run()).isEqualTo(Result.SUCCEEDED);
        cutter.join();
        assertThat(count("ingested_file")).isEqualTo(30);
        assertThat(count("ingestion_run")).isEqualTo(1);
    }

    @Test
    void waitsAfterRepeatedFailuresButAnOperatorDoesNot() throws Exception {
        server.removeFiles(); // No list of securities, so every run fails.
        for (String time : List.of("05:30", "05:35", "05:40")) {
            clock.set("2026-12-24T" + time + ":00Z");
            assertThat(prices.run()).isEqualTo(Result.FAILED);
        }
        clock.set("2026-12-24T06:09:59Z");
        assertThat(prices.run()).isEqualTo(Result.WAITING_AFTER_FAILURES);
        health().andExpect(jsonPath("$.problems", hasItem("REPEATED_FAILURES")))
                .andExpect(jsonPath("$.priceJob.failuresInARow").value(3))
                .andExpect(jsonPath("$.priceJob.nextAttemptAt").value("2026-12-24T06:10:00Z"));

        securities("December232026", security(1, "ABC", "EQ", "ABC LTD"));
        operator(post(ADMIN + "/runs")).andExpect(jsonPath("$.result").value("SUCCEEDED"));
        assertThat(prices.run()).isEqualTo(Result.SUCCEEDED);
        health().andExpect(jsonPath("$.problems", not(hasItem("REPEATED_FAILURES"))));
    }

    @Test
    void anOperatorCanPauseAndResumeTheSchedule() throws Exception {
        schedule("{\"paused\": true}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("reason"));
        schedule("{\"paused\": true, \"reason\": \"Contract check\"}")
                .andExpect(jsonPath("$.pause.reason").value("Contract check"))
                .andExpect(jsonPath("$.pause.since").value("2026-12-24T05:30:20Z"))
                .andExpect(jsonPath("$.problems", hasItem("PAUSED")));
        assertThat(prices.run()).isEqualTo(Result.PAUSED);
        clock.set(EVENING);
        assertThat(dailyPrices.run().result()).isEqualTo(Result.PAUSED);
        operator(post(ADMIN + "/runs")).andExpect(jsonPath("$.result").value("SUCCEEDED"));

        clock.set(ELEVEN_AM);
        schedule("{\"paused\": false}").andExpect(jsonPath("$.pause").value(nullValue()));
        assertThat(prices.run()).isEqualTo(Result.SUCCEEDED);
    }

    @Test
    void fetchesTheMissedPriceFilesOfAnEarlierDay() throws Exception {
        server.put("CM30/DATA/December222026/1.mkt.gz", gzip(price(1, "2026-12-22T10:43", 10_000, 5)));

        operator(post(ADMIN + "/runs").param("tradeDate", "2026-12-22"))
                .andExpect(jsonPath("$.result").value("SUCCEEDED"))
                .andExpect(jsonPath("$.accepted").value(1));
        mvc.perform(get(PRICES)).andExpect(jsonPath("$.data[0].status").value("STALE"));
    }

    @Test
    void isinsMakeStocksMatchHoldings() throws Exception {
        prices.run();
        uploadIsins("symbol,series,isin\nABC,EQ,INE000X01014\nLATER,EQ,INE000X01022\nXYZ,EQ,WRONG\n")
                .andExpect(jsonPath("$.result").value("PARTIAL"))
                .andExpect(jsonPath("$.accepted").value(2))
                .andExpect(jsonPath("$.withIsin").value(1))
                .andExpect(jsonPath("$.rejections[0].line").value(4))
                .andExpect(jsonPath("$.rejections[0].reason").value("INVALID_ISIN"));
        assertThat(symbols("INE000X01014", "INE000X01022")).isEqualTo(Map.of("INE000X01014", Set.of("ABC")));

        // A stock that is listed later gets the ISIN that is already known.
        clock.set("2026-12-24T05:35:20Z");
        securities("December242026", security(1, "ABC", "EQ", "ABC LTD"), security(3, "LATER", "EQ", "LATER LTD"));
        prices.run();
        assertThat(symbols("INE000X01022")).isEqualTo(Map.of("INE000X01022", Set.of("LATER")));

        jdbc.sql("UPDATE data_provider SET can_display = FALSE WHERE code = 'TEST_ISINS'").update();
        assertThat(symbols("INE000X01014")).isEmpty();
    }

    @Test
    void aNewSymbolLosesItsIsinUntilTheNewSymbolIsMapped() throws Exception {
        prices.run();
        uploadIsins("symbol,series,isin\nABC,EQ,INE000X01014\n");
        securities("December242026", security(1, "NEWNAME", "EQ", "NEW NAME LTD"), security(2, "XYZ", "EQ", "XYZ LTD"));
        prices.run();

        assertThat(symbols("INE000X01014")).isEmpty();
        assertThat(jdbc.sql("SELECT message FROM ingestion_run ORDER BY id DESC LIMIT 1").query(String.class).single())
                .isEqualTo("Symbols changed: ABC to NEWNAME");
        uploadIsins("symbol,series,isin\nNEWNAME,EQ,INE000X01014\n");
        assertThat(symbols("INE000X01014")).isEqualTo(Map.of("INE000X01014", Set.of("NEWNAME")));
        assertThat(count("security_isin")).isEqualTo(1);
    }

    @Test
    void ignoresAStockThatIsNoLongerListed() throws Exception {
        prices.run();
        uploadIsins("symbol,series,isin\nABC,EQ,INE000X01014\n");
        securities("December242026", security(2, "XYZ", "EQ", "XYZ LTD"));
        prices.run();

        assertThat(symbols("INE000X01014")).isEmpty();
        health().andExpect(jsonPath("$.prices.listed").value(1))
                .andExpect(jsonPath("$.prices.securitiesListedOn").value("2026-12-24"));
    }

    @Test
    void refusesIsinsWithoutRightsOrFromAnInventedSource() throws Exception {
        String content = "symbol,series,isin\nABC,EQ,INE000X01014\n";
        for (String source : List.of("AMFI", "UNKNOWN", "INVENTED_ISINS")) {
            operator(upload(content).param("provider", source)).andExpect(jsonPath("$.result").value("NOT_PERMITTED"));
        }
        uploadIsins("<html>").andExpect(jsonPath("$.result").value("FAILED"))
                .andExpect(jsonPath("$.message", containsString("symbol,series,isin")));
        assertThat(count("security_isin")).isZero();
    }

    @Test
    void healthNamesEveryProblemAndIsEmptyWhenAllIsWell() throws Exception {
        jdbc.sql("UPDATE data_provider SET can_store = FALSE, can_display = FALSE, rights_end_on = '2027-01-10' "
                + "WHERE code = 'NSE_SNAPSHOT15'").update();
        health().andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.provider").value("NSE_SNAPSHOT15"))
                .andExpect(jsonPath("$.problems", contains("STORE_RIGHT_NOT_CONFIRMED", "DISPLAY_RIGHT_NOT_CONFIRMED",
                        "RIGHTS_END_SOON", "NO_PRICES", "DAILY_PRICES_MISSING")));

        jdbc.sql("UPDATE data_provider SET can_store = TRUE, can_display = TRUE, rights_end_on = '2027-12-31' "
                + "WHERE code = 'NSE_SNAPSHOT15'").update();
        endOfDay("2026-12-23", daily("ABC", "EQ", "101.00", "99.00", "99.50", "100.00", "98.00", 10));
        dailyRun("2026-12-23");
        prices(1, price(1, "2026-12-24T10:10", 10_000, 5), price(2, "2026-12-24T10:44", 10_000, 5));
        prices.run();
        health().andExpect(jsonPath("$.problems", contains("STOCKS_WITHOUT_ISIN")))
                .andExpect(jsonPath("$.prices.status").value("DELAYED"))
                .andExpect(jsonPath("$.prices.listed").value(2))
                .andExpect(jsonPath("$.prices.stale").value(1))
                .andExpect(jsonPath("$.prices.latestDailyDate").value("2026-12-23"))
                .andExpect(jsonPath("$.priceJob.lastSuccessAt").value("2026-12-24T05:30:20Z"))
                .andExpect(jsonPath("$.holidaysKnownUntil").value("2027-12-31"));

        uploadIsins("symbol,series,isin\nABC,EQ,INE000X01014\nXYZ,EQ,INE000X01022\n");
        health().andExpect(jsonPath("$.problems").isEmpty());

        clock.set("2027-11-20T06:00:00Z");
        health().andExpect(jsonPath("$.problems", hasItem("HOLIDAYS_MISSING")));
    }

    @Test
    void listsRunsNewestFirst() throws Exception {
        prices.run();
        uploadIsins("symbol,series,isin\nABC,EQ,INE000X01014\n");

        operator(get(ADMIN + "/runs").param("size", "1"))
                .andExpect(jsonPath("$.page.totalElements").value(2))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].job").value("STOCK_ISINS"))
                .andExpect(jsonPath("$.data[0].startedBy").value("OPERATOR"));
        operator(get(ADMIN + "/runs").param("page", "1").param("size", "1"))
                .andExpect(jsonPath("$.data[0].job").value("STOCK_PRICES"))
                .andExpect(jsonPath("$.data[0].status").value("SUCCEEDED"));
    }

    @ParameterizedTest
    @CsvSource({
            "runs?tradeDate=2026-12-25, tradeDate", "runs?tradeDate=2026-12-28, tradeDate",
            "runs?tradeDate=2026-12-04, tradeDate", "daily-runs?from=2026-12-23&to=2026-12-22, from",
            "daily-runs?from=2026-12-26&to=2026-12-27, to", "daily-runs?from=2025-01-01&to=2026-12-23, from",
            "daily-runs?from=2026-11-01&to=2026-11-30, from"})
    void refusesDaysWithoutPrices(String path, String field) throws Exception {
        operator(post(ADMIN + "/" + path)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value(field));
        assertThat(count("ingestion_run")).isZero();
    }

    @ParameterizedTest
    @CsvSource({"GET, health", "GET, runs", "POST, runs", "POST, daily-runs", "POST, isins", "PUT, schedule"})
    void nobodyElseCanSeeOrControlAnything(String method, String path) throws Exception {
        HttpMethod verb = HttpMethod.valueOf(method);
        mvc.perform(request(verb, ADMIN + "/" + path))
                .andExpect(method.equals("GET") ? status().isUnauthorized() : status().isForbidden());
        mvc.perform(request(verb, ADMIN + "/" + path)
                        .header("Authorization", "Bearer wrong"))
                .andExpect(status().isForbidden());
    }

    private ResultActions health() throws Exception {
        return operator(get(ADMIN + "/health")).andExpect(status().isOk());
    }

    private ResultActions schedule(String body) throws Exception {
        return operator(put(ADMIN + "/schedule").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions dailyRun(String day) throws Exception {
        return operator(post(ADMIN + "/daily-runs").param("from", day).param("to", day));
    }

    private ResultActions uploadIsins(String content) throws Exception {
        return operator(upload(content).param("provider", "TEST_ISINS"));
    }

    private static AbstractMockHttpServletRequestBuilder<?> upload(String content) {
        return multipart(ADMIN + "/isins").file(
                new MockMultipartFile("file", "isins.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8)));
    }

    private ResultActions operator(AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + TOKEN));
    }

    private Map<String, Set<String>> symbols(String... isins) {
        return lookup.byIsin(List.of(isins)).orElseThrow().symbols();
    }

    private static void securities(String folder, byte[]... records) throws Exception {
        server.put("CM30/SECURITY/" + folder + "/Securities.dat", file(records));
    }

    private static void prices(int number, byte[]... records) throws Exception {
        server.put("CM30/DATA/December242026/" + number + ".mkt.gz", gzip(file(records)));
    }

    private static void endOfDay(String date, byte[]... lines) throws Exception {
        LocalDate day = LocalDate.parse(date);
        server.put("CM30/BHAVCOPY/" + DateTimeFormatter.ofPattern("MMMMddyyyy", Locale.ENGLISH).format(day)
                + "/CMBhavcopy_" + DateTimeFormatter.ofPattern("ddMMyyyy").format(day) + ".txt", file(lines));
    }

    private long count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single();
    }
}
