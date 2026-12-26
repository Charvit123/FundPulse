package com.fundpulse;

import static com.fundpulse.ingestion.adapter.amfi.NavServer.file;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fundpulse.ingestion.adapter.amfi.NavServer;
import com.fundpulse.ingestion.adapter.amfi.NavServer.Answer;
import com.fundpulse.ingestion.api.OfficialNavJob;
import com.fundpulse.ingestion.api.OfficialNavJob.Result;
import com.fundpulse.ingestion.api.OfficialNavJob.Run;
import com.fundpulse.ingestion.api.Trigger;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** From a local NAV server to the API, with invented funds and values. Everything is rolled back after each test. */
@SpringBootTest(properties = {
        "fundpulse.official-nav.provider=AMFI",
        "fundpulse.amfi-nav.retry-delay=PT0.005S",
        "fundpulse.admin.token=" + OfficialNavIntegrationTest.TOKEN})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import({TestDatabase.class, SyntheticPricesIntegrationTest.FixedTime.class})
@Transactional
@Sql({"/fixtures/fund-master.sql", "/fixtures/official-nav.sql"})
class OfficialNavIntegrationTest {

    static final String TOKEN = "only-for-tests-0123456789-0123456789";
    private static final String NAV = "/api/v1/funds/900101/nav";
    private static final String HISTORY = NAV + "/history";
    private static final String RUNS = "/api/v1/admin/official-nav-runs";

    private static NavServer server;

    @Autowired
    OfficialNavJob job;
    @Autowired
    MutableClock clock;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    MockMvc mvc;

    @DynamicPropertySource
    static void source(DynamicPropertyRegistry registry) throws Exception {
        server = new NavServer();
        registry.add("fundpulse.amfi-nav.url", server::url);
    }

    @AfterAll
    static void stop() {
        server.close();
    }

    /** Thursday 24 December 2026, 21:00 IST. */
    @BeforeEach
    void evening() {
        clock.set("2026-12-24T15:30:00Z");
    }

    @Test
    void showsTheLatestNavExactlyAsPublished() throws Exception {
        server.answer(new Answer(200, file(row("900101", "31.4000", "23-Dec-2026"), row("900101", "31.50", "24-Dec-2026")),
                Map.of("Last-Modified", "Thu, 24 Dec 2026 15:00:00 GMT"), false));

        assertThat(run()).isEqualTo(new Run(Result.SUCCEEDED, lastRun(), 2, 0, "2 new, 0 corrected, 0 unchanged"));

        mvc.perform(get(NAV))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=60, public"))
                .andExpect(jsonPath("$.data.schemeCode").value("900101"))
                .andExpect(jsonPath("$.data.currency").value("INR"))
                .andExpect(jsonPath("$.data.officialNav.value").value("31.50"))
                .andExpect(jsonPath("$.data.officialNav.navDate").value("2026-12-24"))
                .andExpect(jsonPath("$.data.officialNav.corrected").value(false))
                .andExpect(jsonPath("$.data.officialNav.sourcePublishedAt").value("2026-12-24T15:00:00Z"))
                .andExpect(jsonPath("$.data.officialNav.receivedAt").value("2026-12-24T15:30:00Z"))
                .andExpect(jsonPath("$.data.late").value(false))
                .andExpect(jsonPath("$.meta.demo").value(false))
                .andExpect(jsonPath("$.meta.sources[0].attribution").value("Source: AMFI"));
    }

    @Test
    void addsNothingWhenTheSameFileComesAgain() {
        server.answer(Answer.ok(file(row("900101", "31.5000", "24-Dec-2026"), row("900101", "31.5000", "24-Dec-2026"))));
        run();
        // The same number in other digits is not a correction.
        server.answer(Answer.ok(file(row("900101", "31.5", "24-Dec-2026"))));

        assertThat(run().message()).isEqualTo("0 new, 0 corrected, 1 unchanged");
        assertThat(run().message()).isEqualTo("0 new, 0 corrected, 1 unchanged");
        assertThat(count("official_nav")).isEqualTo(1);
        assertThat(count("ingested_file")).isEqualTo(2);
    }

    @Test
    void keepsBothVersionsOfACorrectedNav() throws Exception {
        ingest(row("900101", "31.5", "24-Dec-2026"));
        assertThat(ingest(row("900101", "31.7", "24-Dec-2026")).message()).startsWith("0 new, 1 corrected");
        assertThat(ingest(row("900101", "31.5", "24-Dec-2026")).message()).startsWith("0 new, 1 corrected");

        assertThat(jdbc.sql("SELECT source_text || ' ' || is_current FROM official_nav ORDER BY revision")
                .query(String.class).list()).containsExactly("31.5 false", "31.7 false", "31.5 true");
        mvc.perform(get(HISTORY))
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.data[0].value").value("31.5"))
                .andExpect(jsonPath("$.data[0].corrected").value(true));
    }

    @Test
    void buildsAHistoryWithoutFillingMissingDays() throws Exception {
        ingest(row("900101", "31.1", "21-Dec-2026"));
        ingest(row("900101", "31.4", "24-Dec-2026"));
        ingest(row("900101", "31.2", "22-Dec-2026"));

        mvc.perform(get(HISTORY)).andExpect(
                jsonPath("$.data[*].navDate", contains("2026-12-24", "2026-12-22", "2026-12-21")));
        mvc.perform(get(HISTORY + "?from=2026-12-22&to=2026-12-23"))
                .andExpect(jsonPath("$.data[*].value", contains("31.2")))
                .andExpect(jsonPath("$.page.totalElements").value(1));
        mvc.perform(get(HISTORY + "?size=2&page=1"))
                .andExpect(jsonPath("$.data[*].value", contains("31.1")))
                .andExpect(jsonPath("$.page.totalElements").value(3));
        mvc.perform(get(NAV)).andExpect(jsonPath("$.data.officialNav.value").value("31.4"));
    }

    @Test
    void storesUsableRowsAndRecordsWhyOthersWereNot() {
        Run run = ingest(
                row("900101", "31.5", "24-Dec-2026"), row("999999", "10", "24-Dec-2026"),
                row("900102", "0.0000", "24-Dec-2026"), row("900201", "N.A.", "24-Dec-2026"),
                "900202;broken", "900103;INF000X01052;-;Demo;;;10;24-Dec-2026");

        assertThat(run.result()).isEqualTo(Result.SUCCEEDED);
        assertThat(run.message()).isEqualTo("1 new, 0 corrected, 0 unchanged. Rejected: 1 MALFORMED_ROW, "
                + "1 INVALID_VALUE, 1 ZERO_VALUE, 1 UNKNOWN_SCHEME, 1 ISIN_MISMATCH");
        assertThat(jdbc.sql("SELECT records_rejected FROM ingestion_run WHERE id = :id").param("id", run.runId())
                .query(Integer.class).single()).isEqualTo(5);
        assertThat(jdbc.sql("SELECT source_line FROM rejected_nav WHERE record_key = '900202'")
                .query(String.class).single()).isEqualTo("900202;broken");
    }

    @Test
    void usesASchemeAsSoonAsItIsKnown() {
        String[] rows = {row("900999", "10", "24-Dec-2026")};
        assertThat(ingest(rows).result()).isEqualTo(Result.PARTIAL);
        ingest(rows);
        assertThat(count("rejected_nav")).isEqualTo(1);

        jdbc.sql("UPDATE scheme_plan SET scheme_code = '900999' WHERE scheme_code = '900201'").update();
        assertThat(ingest(rows).result()).isEqualTo(Result.SUCCEEDED);
    }

    @Test
    void keepsEarlierNavsWhenTheSourceFails() throws Exception {
        ingest(row("900101", "31.4", "23-Dec-2026"));
        server.answer(Answer.status(503));
        Run failed = run();
        assertThat(failed.result()).isEqualTo(Result.FAILED);
        assertThat(failed.message()).contains("the server answered 503");
        server.answer(Answer.ok("<html>Maintenance</html>"));
        assertThat(run().message()).contains("expected header");
        server.answer(Answer.ok(file()));
        assertThat(run().message()).isEqualTo("The NAV file has no rows.");

        assertThat(jdbc.sql("SELECT count(*) FROM ingestion_run WHERE status = 'FAILED' AND finished_at IS NOT NULL "
                + "AND message IS NOT NULL").query(Integer.class).single()).isEqualTo(3);
        mvc.perform(get(NAV)).andExpect(jsonPath("$.data.officialNav.value").value("31.4"));
    }

    @Test
    void refusesAFileThatIsMuchShorterThanTheLastOne() {
        String[] rows = IntStream.range(0, 10).mapToObj(day -> row("900101", "31", (10 + day) + "-Nov-2026"))
                .toArray(String[]::new);
        ingest(rows);

        Run cut = ingest(Arrays.copyOf(rows, 7));
        assertThat(cut.result()).isEqualTo(Result.FAILED);
        assertThat(cut.message()).isEqualTo(
                "The NAV file has 7 rows, but the last one had 10. It is probably incomplete.");
        // The comparison is with the last usable file, not with the refused one.
        assertThat(ingest(Arrays.copyOf(rows, 7)).result()).isEqualTo(Result.FAILED);
        assertThat(ingest(Arrays.copyOf(rows, 8)).result()).isEqualTo(Result.SUCCEEDED);
    }

    @Test
    void marksALargeChangeButStillShowsIt() throws Exception {
        ingest(row("900101", "100", "22-Dec-2026"), row("900101", "120", "23-Dec-2026"),
                row("900101", "95.9", "24-Dec-2026"));

        assertThat(jdbc.sql("SELECT large_change FROM official_nav ORDER BY nav_date").query(Boolean.class).list())
                .containsExactly(false, false, true);
        mvc.perform(get(NAV)).andExpect(jsonPath("$.data.officialNav.value").value("95.9"));
    }

    /** 25 December is a holiday and 26 December a Saturday, so the 24th stays the expected day. */
    @ParameterizedTest
    @CsvSource({
            "2026-12-25T05:29:00Z, 2026-12-23, false",
            "2026-12-25T05:30:00Z, 2026-12-24, true",
            "2026-12-28T06:00:00Z, 2026-12-24, true"})
    void saysWhenANavIsLate(String now, String expected, boolean late) throws Exception {
        ingest(row("900101", "31.4", "23-Dec-2026"));
        clock.set(now);

        mvc.perform(get(NAV))
                .andExpect(jsonPath("$.data.expectedNavDate").value(expected))
                .andExpect(jsonPath("$.data.late").value(late));
    }

    @Test
    void saysThatNoNavIsAvailableInsteadOfShowingZero() throws Exception {
        mvc.perform(get(NAV))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.officialNav").value(nullValue()))
                .andExpect(jsonPath("$.data.late").value(nullValue()))
                .andExpect(jsonPath("$.meta.sources").isEmpty());
        mvc.perform(get(HISTORY)).andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void fetchesNothingWithoutTheRightToStoreAndShowsNothingWithoutTheRightToDisplay() throws Exception {
        ingest(row("900101", "31.4", "24-Dec-2026"));
        jdbc.sql("UPDATE data_provider SET can_store = FALSE, can_display = FALSE WHERE code = 'AMFI'").update();
        server.answer(Answer.ok(file()));

        assertThat(run().result()).isEqualTo(Result.NOT_PERMITTED);
        assertThat(server.requests()).isZero();
        mvc.perform(get(NAV)).andExpect(jsonPath("$.data.officialNav").value(nullValue()));
        mvc.perform(get(HISTORY)).andExpect(jsonPath("$.page.totalElements").value(0));
    }

    @Test
    void doesNotRunTwiceAtTheSameTime() {
        jdbc.sql("INSERT INTO ingestion_run (job, provider_code, status, started_at, lease_until) "
                + "VALUES ('OFFICIAL_NAV', 'AMFI', 'RUNNING', '2026-12-24T15:29Z', '2026-12-24T15:40Z')").update();

        assertThat(run().result()).isEqualTo(Result.ALREADY_RUNNING);
    }

    @ParameterizedTest
    @CsvSource({
            "/api/v1/funds/900999/nav, 404", "/api/v1/funds/DEMO-502/nav, 404", "/api/v1/funds/DEMO-502/nav/history, 404",
            "/api/v1/funds/bad_code/nav, 400", "/api/v1/funds/900101/nav/history?size=101, 400",
            "/api/v1/funds/900101/nav/history?from=24-12-2026, 400",
            "/api/v1/funds/900101/nav/history?from=2026-12-24&to=2026-12-23, 400"})
    void refusesUnknownOrHiddenFundsAndInvalidInput(String path, int expected) throws Exception {
        // The hidden plan's source is AMFI, which may be shown in the other tests of this class.
        jdbc.sql("UPDATE data_provider SET can_display = FALSE WHERE code = 'AMFI'").update();
        mvc.perform(get(path)).andExpect(status().is(expected));
    }

    @Test
    void namesTheDateThatDoesNotFit() throws Exception {
        mvc.perform(get(HISTORY + "?from=2026-12-24&to=2026-12-23"))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("from"))
                .andExpect(jsonPath("$.detail").value("from must not be after to."));
    }

    @Test
    void anOperatorCanStartARun() throws Exception {
        server.answer(Answer.ok(file(row("900101", "31.4", "24-Dec-2026"))));

        mvc.perform(post(RUNS).header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.result").value("SUCCEEDED"))
                .andExpect(jsonPath("$.accepted").value(1));
        assertThat(jdbc.sql("SELECT started_by FROM ingestion_run").query(String.class).single())
                .isEqualTo("OPERATOR");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Bearer wrong", "Bearer ", "Basic " + TOKEN, "Bearer " + TOKEN + "x", TOKEN})
    void nobodyElseCanStartARun(String authorization) throws Exception {
        server.answer(Answer.ok(file()));
        mvc.perform(post(RUNS)).andExpect(status().isForbidden());
        mvc.perform(post(RUNS).header("Authorization", authorization))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        assertThat(server.requests()).isZero();
    }

    @Test
    void theTokenOpensNothingElse() throws Exception {
        String authorization = "Bearer " + TOKEN;
        mvc.perform(get(RUNS).header("Authorization", authorization)).andExpect(status().isMethodNotAllowed());
        mvc.perform(post("/api/v1/admin/other").header("Authorization", authorization))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/admin/session").header("Authorization", authorization))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/funds").header("Authorization", authorization)).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "INSERT INTO official_nav (scheme_plan_id, nav_date, revision, nav, source_text, is_current, large_change, "
                    + "provider_code, received_at, ingestion_run_id) SELECT scheme_plan_id, nav_date, 2, nav, "
                    + "source_text, TRUE, FALSE, provider_code, received_at, ingestion_run_id FROM official_nav",
            "UPDATE official_nav SET nav = 31.5",
            "UPDATE official_nav SET source_text = 'N.A.'",
            "UPDATE official_nav SET nav = 0, source_text = '0'"})
    void databaseRefusesInconsistentNavs(String sql) {
        ingest(row("900101", "31.4", "24-Dec-2026"));
        assertThatThrownBy(() -> jdbc.sql(sql).update()).isInstanceOf(DataIntegrityViolationException.class);
    }

    /** Otherwise one corrected typing error would mark every later return over that day for good. */
    @Test
    void comparesTheNextNavAgainAfterACorrection() {
        ingest(row("900101", "100", "21-Dec-2026"), row("900101", "1005", "22-Dec-2026"),
                row("900101", "101", "23-Dec-2026"));
        assertThat(largeChanges("900101")).containsExactly(false, true, true);

        ingest(row("900101", "100", "21-Dec-2026"), row("900101", "100.5", "22-Dec-2026"),
                row("900101", "101", "23-Dec-2026"));
        assertThat(largeChanges("900101")).containsExactly(false, false, false);
        ingest(row("900101", "100", "21-Dec-2026"), row("900101", "1005", "22-Dec-2026"),
                row("900101", "101", "23-Dec-2026"));
        assertThat(largeChanges("900101")).containsExactly(false, true, true);
    }

    @Test
    void comparesTheNextNavAgainWhenAnEarlierOneArrivesLate() {
        ingest(row("900101", "100", "21-Dec-2026"), row("900101", "130", "23-Dec-2026"));
        assertThat(largeChanges("900101")).containsExactly(false, true);
        ingest(row("900101", "115", "22-Dec-2026"), row("900101", "130", "23-Dec-2026"));
        assertThat(largeChanges("900101")).containsExactly(false, false, false);
    }

    private List<Boolean> largeChanges(String schemeCode) {
        return jdbc.sql("""
                        SELECT large_change FROM official_nav n JOIN scheme_plan p ON p.id = n.scheme_plan_id
                        WHERE p.scheme_code = :code AND is_current ORDER BY nav_date
                        """)
                .param("code", schemeCode).query(Boolean.class).list();
    }

    private Run ingest(String... rows) {
        server.answer(Answer.ok(file(rows)));
        return run();
    }

    private Run run() {
        return job.run(Trigger.SCHEDULE);
    }

    private long lastRun() {
        return jdbc.sql("SELECT max(id) FROM ingestion_run").query(Long.class).single();
    }

    private long count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single();
    }

    private static String row(String code, String value, String date) {
        return code + ";-;-;Demo Fund;Direct Plan;Growth Option;" + value + ";" + date;
    }
}
