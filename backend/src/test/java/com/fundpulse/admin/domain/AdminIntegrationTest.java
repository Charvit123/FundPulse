package com.fundpulse.admin.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fundpulse.MutableClock;
import com.fundpulse.TestDatabase;
import com.fundpulse.admin.persistence.AccountRepository;
import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Over a real connection with real cookies. Thursday 24 December 2026, 11:00 IST, is in market hours. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
        "fundpulse.market-data.provider=SYNTHETIC",
        "fundpulse.nse-snapshot.username=nse-user-value",
        "fundpulse.nse-snapshot.private-key-file=/no/such/key-value",
        "fundpulse.nse-snapshot.private-key-passphrase=REPLACE_WITH_KEY_PASSPHRASE",
        "fundpulse.admin.token=" + AdminIntegrationTest.TOKEN,
        "fundpulse.admin.code-key=" + AdminIntegrationTest.CODE_KEY})
@ActiveProfiles("test")
@Import({TestDatabase.class, AdminIntegrationTest.FixedTime.class})
@ExtendWith(OutputCaptureExtension.class)
class AdminIntegrationTest {

    static final String TOKEN = "only-for-tests-0123456789-0123456789";
    static final String CODE_KEY = "only-for-tests-code-key-0123456789-0123456789";
    private static final String CODE_SECRET = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";
    private static final String PASSWORD = "correct horse battery";
    private static final String ELEVEN_AM = "2026-12-24T05:30:20Z";

    @LocalServerPort
    int port;
    @Autowired
    MutableClock clock;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    AccountRepository accounts;
    @Autowired
    SignInService signIns;
    @Autowired
    CodeSecrets secrets;
    @Autowired
    AdminSettings settings;
    @Autowired
    AuditLog audit;
    @Autowired
    TransactionTemplate transaction;
    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping mappings;

    private final HttpClient http = HttpClient.newHttpClient();
    private long auditBefore;

    @BeforeEach
    void start() {
        clock.set(ELEVEN_AM);
        clearRuns();
        jdbc.sql("DELETE FROM admin_account").update();
        auditBefore = jdbc.sql("SELECT COALESCE(max(id), 0) FROM admin_audit_entry").query(Long.class).single();
        command("SAVE", "olivia", "OPERATOR", PASSWORD, CODE_SECRET);
        command("SAVE", "victor", "VIEWER", PASSWORD, CODE_SECRET);
    }

    @AfterEach
    void clean() {
        jdbc.sql("""
                UPDATE data_provider SET can_store = FALSE, can_display = FALSE, can_derive = FALSE,
                    rights_end_on = NULL, evidence_url = NULL, reviewed_by = NULL, reviewed_on = NULL WHERE code = 'AMFI'
                """).update();
        clearRuns();
        jdbc.sql("DELETE FROM reconciliation_run").update();
        jdbc.sql("DELETE FROM admin_account").update();
    }

    /** The database is shared with the other test classes. */
    private void clearRuns() {
        jdbc.sql("TRUNCATE stock_price, ingested_file, ingestion_run, ingestion_pause, security, price_feed_state CASCADE")
                .update();
    }

    @Test
    void signsAPersonInWithAProtectedCookie() throws Exception {
        Browser browser = new Browser();
        HttpResponse<String> before = browser.send("GET", "/session", null);
        assertThat(this.<Object>read(before, "$.account")).isNull();
        String oldToken = browser.cookies.get("XSRF-TOKEN");

        HttpResponse<String> answer = browser.signIn("Olivia ", PASSWORD, code());
        assertThat(answer.statusCode()).isEqualTo(200);
        assertThat(this.<String>read(answer, "$.account.username")).isEqualTo("olivia");
        assertThat(this.<String>read(answer, "$.account.role")).isEqualTo("OPERATOR");
        assertThat(this.<String>read(answer, "$.account.sessionEndsAt")).isEqualTo("2026-12-24T13:30:20Z");
        assertThat(answer.headers().firstValue("Cache-Control")).hasValueSatisfying(
                value -> assertThat(value).contains("no-store"));
        assertThat(answer.headers().allValues("Set-Cookie"))
                .anySatisfy(cookie -> assertThat(cookie).startsWith("FUNDPULSE_ADMIN_SESSION=")
                        .contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1/admin"))
                .anySatisfy(cookie -> assertThat(cookie).startsWith("XSRF-TOKEN=")
                        .contains("Secure", "SameSite=Strict", "Path=/").doesNotContain("HttpOnly"));
        assertThat(browser.cookies.get("XSRF-TOKEN")).isNotEqualTo(oldToken);
        assertThat(browser.send("GET", "/overview", null).statusCode()).isEqualTo(200);
        assertThat(auditEntries()).endsWith("olivia SIGN_IN null DONE");
    }

    @Test
    void aSessionNumberFromSomeoneElseIsNotUsed() throws Exception {
        Browser browser = new Browser();
        browser.cookies.put("FUNDPULSE_ADMIN_SESSION", "0123456789ABCDEF0123456789ABCDEF");
        browser.signIn("olivia", PASSWORD, code());
        assertThat(browser.cookies.get("FUNDPULSE_ADMIN_SESSION")).isNotEqualTo("0123456789ABCDEF0123456789ABCDEF");
    }

    @Test
    void neverSaysWhyASignInWasRefused(CapturedOutput output) throws Exception {
        command("SAVE", "former", "OPERATOR", PASSWORD, CODE_SECRET);
        command("DISABLE", "former", "", "", "");
        List<String> answers = new ArrayList<>();
        String wrongCode = code().equals("000000") ? "000001" : "000000";
        for (String[] attempt : new String[][] {{"olivia", "wrong password 123", code()}, {"olivia", PASSWORD, wrongCode},
                {"olivia", PASSWORD, ""}, {"nobody", PASSWORD, code()}, {"former", PASSWORD, code()},
                {"olivia", "x".repeat(100), code()}, {"", "", ""}}) {
            HttpResponse<String> answer = new Browser().signIn(attempt[0], attempt[1], attempt[2]);
            assertThat(answer.statusCode()).isEqualTo(401);
            answers.add(answer.body().replaceAll("\"requestId\":\"[^\"]*\"", ""));
        }
        assertThat(answers).containsOnly(answers.getFirst());
        assertThat(answers.getFirst()).contains("SIGN_IN_REQUIRED");
        assertThat(output).doesNotContain(PASSWORD, "wrong password 123", CODE_SECRET, TOKEN, CODE_KEY, "nobody");
        assertThat(jdbc.sql("SELECT code_secret FROM admin_account WHERE username = 'olivia'").query(String.class)
                .single()).doesNotContain(CODE_SECRET);
    }

    @Test
    void acceptsEachCodeOnlyOnce() throws Exception {
        String code = code();
        assertThat(new Browser().signIn("olivia", PASSWORD, code).statusCode()).isEqualTo(200);
        assertThat(new Browser().signIn("olivia", PASSWORD, code).statusCode()).isEqualTo(401);
        clock.set("2026-12-24T05:30:50Z");
        assertThat(new Browser().signIn("olivia", PASSWORD, code()).statusCode()).isEqualTo(200);
    }

    @Test
    void locksAnAccountAfterFiveWrongAttempts() throws Exception {
        Browser open = signedIn("olivia");
        clock.set("2026-12-24T05:31:20Z");
        for (int attempt = 1; attempt <= 5; attempt++) {
            assertThat(new Browser().signIn("olivia", "wrong password 123", code()).statusCode()).isEqualTo(401);
        }
        assertThat(new Browser().signIn("olivia", PASSWORD, code()).statusCode()).isEqualTo(401);
        clock.set("2026-12-24T05:46:19Z");
        assertThat(new Browser().signIn("olivia", PASSWORD, code()).statusCode()).isEqualTo(401);
        assertThat(auditEntries().stream().filter(entry -> entry.endsWith("REFUSED"))).hasSize(4);
        assertThat(auditEntries()).endsWith("olivia SIGN_IN null LOCKED");
        // Someone who guesses cannot throw out the person who is signed in.
        assertThat(open.send("GET", "/jobs", null).statusCode()).isEqualTo(200);

        clock.set("2026-12-24T05:46:20Z");
        assertThat(new Browser().signIn("olivia", PASSWORD, code()).statusCode()).isEqualTo(200);
    }

    @Test
    void sessionsEndWithTheAccountTheTimeOrTheSignOut() throws Exception {
        Browser disabled = signedIn("victor");
        command("DISABLE", "victor", "", "", "");
        assertThat(disabled.send("GET", "/jobs", null).statusCode()).isEqualTo(401);

        Browser changed = signedIn("olivia");
        command("SAVE", "olivia", "VIEWER", PASSWORD, CODE_SECRET);
        assertThat(changed.send("GET", "/jobs", null).statusCode()).isEqualTo(401);

        clock.set("2026-12-24T05:31:20Z");
        Browser signedOut = signedIn("olivia");
        String session = signedOut.cookies.get("FUNDPULSE_ADMIN_SESSION");
        assertThat(signedOut.send("DELETE", "/session", null).statusCode()).isEqualTo(200);
        signedOut.cookies.put("FUNDPULSE_ADMIN_SESSION", session);
        assertThat(signedOut.send("GET", "/jobs", null).statusCode()).isEqualTo(401);

        clock.set("2026-12-24T05:32:20Z");
        Browser old = signedIn("olivia");
        clock.set("2026-12-24T13:32:20Z");
        assertThat(old.send("GET", "/jobs", null).statusCode()).isEqualTo(401);
        assertThat(this.<Object>read(old.send("GET", "/session", null), "$.account")).isNull();
    }

    /** Goes through every address that exists, so that a new one cannot be forgotten. */
    @Test
    void everyAdminAddressIsClosedToVisitorsAndChangesNeedAnOperator() throws Exception {
        Browser visitor = new Browser();
        visitor.send("GET", "/session", null);
        Browser viewer = signedIn("victor");
        int checked = 0;
        for (var mapping : mappings.getHandlerMethods().keySet()) {
            for (String pattern : mapping.getPatternValues()) {
                if (!pattern.startsWith("/api/v1/admin") || pattern.equals("/api/v1/admin/session")) {
                    continue;
                }
                String path = pattern.substring("/api/v1/admin".length()).replace("{job}", "OFFICIAL_NAV")
                        .replace("{code}", "AMFI").replace("{fileId}", "1");
                for (var method : mapping.getMethodsCondition().getMethods()) {
                    String verb = method.name();
                    assertThat(visitor.send(verb, path, null).statusCode()).as(verb + path).isEqualTo(401);
                    assertThat(withToken(verb, path, "wrong", null).statusCode()).as(verb + path).isEqualTo(403);
                    if (!verb.equals("GET")) {
                        assertThat(viewer.send(verb, path, null).statusCode()).as(verb + path).isEqualTo(403);
                    }
                    checked++;
                }
            }
        }
        assertThat(checked).isGreaterThanOrEqualTo(19);
        assertThat(viewer.send("GET", "/not-there", null).statusCode()).isEqualTo(404);
        assertThat(visitor.send("GET", "/not-there", null).statusCode()).isEqualTo(401);
    }

    @Test
    void anotherSiteCannotUseTheCookie() throws Exception {
        Browser browser = signedIn("olivia");
        browser.sendsCsrfHeader = false;
        assertThat(browser.send("POST", "/jobs/STOCK_PRICES/runs", null).statusCode()).isEqualTo(403);
        assertThat(browser.send("DELETE", "/session", null).statusCode()).isEqualTo(403);
        assertThat(new Browser().without().signIn("olivia", PASSWORD, code()).statusCode()).isEqualTo(403);
        assertThat(jdbc.sql("SELECT count(*) FROM ingestion_run").query(Long.class).single()).isZero();
    }

    @Test
    void theTokenWorksForScriptsButNotAsAPerson() throws Exception {
        assertThat(withToken("GET", "/overview", TOKEN, null).statusCode()).isEqualTo(200);
        assertThat(withToken("GET", "/session", TOKEN, null).statusCode()).isEqualTo(403);
        assertThat(withToken("PUT", "/providers/AMFI/rights", TOKEN,
                "{\"rights\": [], \"evidenceUrl\": null}").statusCode()).isEqualTo(403);
        assertThat(withToken("POST", "/jobs/STOCK_PRICES/runs", TOKEN, null).statusCode()).isEqualTo(200);
        assertThat(auditEntries()).endsWith("token RUN_JOB STOCK_PRICES STARTED", "token RUN_JOB STOCK_PRICES SUCCEEDED");
    }

    @Test
    void anOperatorStartsAJobAndSeesItsRun() throws Exception {
        Browser browser = signedIn("olivia");
        HttpResponse<String> answer = browser.send("POST", "/jobs/STOCK_PRICES/runs", "{}");
        assertThat(this.<String>read(answer, "$.result")).isEqualTo("SUCCEEDED");
        int runId = read(answer, "$.runId");

        HttpResponse<String> runs = browser.send("GET", "/runs?job=STOCK_PRICES&status=SUCCEEDED", null);
        assertThat(this.<Integer>read(runs, "$.page.totalElements")).isEqualTo(1);
        assertThat(this.<Integer>read(runs, "$.data[0].id")).isEqualTo(runId);
        assertThat(this.<String>read(runs, "$.data[0].startedBy")).isEqualTo("OPERATOR");
        assertThat(this.<Integer>read(browser.send("GET", "/runs?status=FAILED", null), "$.page.totalElements"))
                .isZero();

        HttpResponse<String> jobs = browser.send("GET", "/jobs", null);
        assertThat(this.<List<String>>read(jobs, "$.data[?(@.job == 'STOCK_PRICES')].lastRun.status"))
                .containsExactly("SUCCEEDED");
        // The schedules are switched off in tests.
        assertThat(this.<List<Boolean>>read(jobs, "$.data[*].scheduled")).containsOnly(false);

        HttpResponse<String> log = browser.send("GET", "/audit-log?size=2", null);
        assertThat(this.<List<String>>read(log, "$.data[*].outcome")).containsExactly("SUCCEEDED", "STARTED");
        assertThat(this.<List<String>>read(log, "$.data[*].requestId"))
                .containsOnly(answer.headers().firstValue("X-Request-Id").orElseThrow());
        assertThat(this.<Integer>read(log, "$.data[0].details.runId")).isEqualTo(runId);
    }

    @Test
    void runsOfAllJobsAreInOneOrder() throws Exception {
        jdbc.sql("""
                INSERT INTO reconciliation_run (status, started_by, from_date, to_date, started_at, lease_until, finished_at)
                VALUES ('FAILED', 'SCHEDULE', '2026-12-23', '2026-12-23', '2026-12-24T05:00Z', '2026-12-24T05:05Z',
                        '2026-12-24T05:01Z')
                """).update();
        for (String start : List.of("04:00", "05:10")) {
            jdbc.sql("""
                    INSERT INTO ingestion_run (job, provider_code, status, started_at, lease_until, finished_at)
                    VALUES ('STOCK_PRICES', 'SYNTHETIC', 'SUCCEEDED', :start::TIMESTAMPTZ, now(), :start::TIMESTAMPTZ)
                    """).param("start", "2026-12-24T" + start + "Z").update();
        }
        Browser viewer = signedIn("victor");
        assertThat(this.<List<String>>read(viewer.send("GET", "/runs?size=2", null), "$.data[*].job"))
                .containsExactly("STOCK_PRICES", "RECONCILIATION");
        HttpResponse<String> second = viewer.send("GET", "/runs?size=2&page=1", null);
        assertThat(this.<List<String>>read(second, "$.data[*].startedAt")).containsExactly("2026-12-24T04:00:00Z");
        assertThat(this.<Integer>read(second, "$.page.totalElements")).isEqualTo(3);

        HttpResponse<String> metrics = viewer.send("GET", "/metrics", null);
        assertThat(this.<List<Integer>>read(metrics, "$.jobs[?(@.job == 'RECONCILIATION')].failed")).containsExactly(1);
        assertThat(this.<List<Integer>>read(metrics, "$.jobs[?(@.job == 'RECONCILIATION')].averageMillis"))
                .containsExactly(60_000);
        assertThat(this.<Integer>read(metrics, "$.requests.total")).isPositive();
        assertThat(this.<Integer>read(metrics, "$.databaseConnectionsMax")).isEqualTo(5);
        assertThat(this.<List<String>>read(viewer.send("GET", "/overview", null),
                "$.problems[?(@.area == 'RECONCILIATION')].code")).containsExactly("LAST_RUN_FAILED");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "/jobs/STOCK_PRICES/runs | {\"from\": \"2026-12-23\"} | from",
            "/jobs/STOCK_PRICES/runs | {\"tradeDate\": \"2026-12-25\"} | tradeDate",
            "/jobs/DAILY_STOCK_PRICES/runs | {\"from\": \"2026-12-23\"} | to",
            "/jobs/RECONCILIATION/runs | {\"from\": \"2026-12-25\"} | from",
            "/jobs/STOCK_ISINS/runs | {} | job",
            "/jobs/SOMETHING/runs | {} | job"})
    void refusesInputThatAJobCannotUse(String path, String body, String field) throws Exception {
        HttpResponse<String> answer = signedIn("olivia").send("POST", path, body);
        assertThat(answer.statusCode()).isEqualTo(400);
        assertThat(this.<String>read(answer, "$.errors[0].field")).isEqualTo(field);
        assertThat(jdbc.sql("SELECT count(*) FROM ingestion_run").query(Long.class).single()).isZero();
    }

    @Test
    void startsTheOtherJobsWithTheirOwnAnswers() throws Exception {
        Browser browser = signedIn("olivia");
        for (String[] expected : new String[][] {{"OFFICIAL_NAV", "NO_PROVIDER"}, {"INDICATIVE_NAV", "NO_PRICES"},
                {"CLOSING_ESTIMATE", "MARKET_OPEN"}, {"RECONCILIATION", "SUCCEEDED"}}) {
            HttpResponse<String> answer = browser.send("POST", "/jobs/" + expected[0] + "/runs", null);
            assertThat(this.<String>read(answer, "$.result")).as(expected[0]).isEqualTo(expected[1]);
        }
    }

    @Test
    void refusesTextThatTheDatabaseCannotStore() throws Exception {
        assertThat(new Browser().signIn("oli\\u0000via", PASSWORD, code()).statusCode()).isEqualTo(400);

        HttpResponse<String> pause = signedIn("olivia").send("PUT", "/jobs/OFFICIAL_NAV/schedule",
                "{\"paused\": true, \"reason\": \"a\\u0000b\"}");
        assertThat(pause.statusCode()).isEqualTo(400);
        assertThat(this.<String>read(pause, "$.code")).isEqualTo("INVALID_REQUEST");
        assertThat(jdbc.sql("SELECT count(*) FROM ingestion_pause").query(Long.class).single()).isZero();
    }

    @Test
    void pausesAndResumesWithAReason() throws Exception {
        Browser browser = signedIn("olivia");
        assertThat(browser.send("PUT", "/jobs/OFFICIAL_NAV/schedule", "{\"paused\": true}").statusCode()).isEqualTo(400);
        assertThat(browser.send("PUT", "/jobs/RECONCILIATION/schedule", "{\"paused\": false}").statusCode())
                .isEqualTo(400);

        browser.send("PUT", "/jobs/OFFICIAL_NAV/schedule", "{\"paused\": true, \"reason\": \"Source is down\"}");
        HttpResponse<String> jobs = browser.send("PUT", "/jobs/DAILY_STOCK_PRICES/schedule",
                "{\"paused\": true, \"reason\": \"Contract\"}");
        assertThat(this.<List<String>>read(jobs, "$.data[?(@.pause != null)].pause.reason"))
                .containsExactly("Contract", "Contract", "Source is down");
        assertThat(auditEntries()).endsWith("olivia PAUSE_JOB OFFICIAL_NAV DONE", "olivia PAUSE_JOB STOCK_PRICES DONE");

        jobs = browser.send("PUT", "/jobs/OFFICIAL_NAV/schedule", "{\"paused\": false}");
        assertThat(this.<List<String>>read(jobs, "$.data[?(@.job == 'OFFICIAL_NAV' && @.pause != null)].job")).isEmpty();
    }

    @Test
    void recordsRightsWithTheReviewerAndTheValuesBefore() throws Exception {
        Browser browser = signedIn("olivia");
        String rights = "/providers/AMFI/rights";
        assertThat(this.<String>read(browser.send("PUT", rights, "{\"rights\": [\"STORE\"]}"), "$.errors[0].field"))
                .isEqualTo("evidenceUrl");
        assertThat(browser.send("PUT", "/providers/SYNTHETIC/rights", "{\"rights\": []}").statusCode()).isEqualTo(400);
        assertThat(browser.send("PUT", "/providers/NOTHING/rights", "{\"rights\": []}").statusCode()).isEqualTo(404);
        assertThat(browser.send("PUT", rights, "{\"rights\": [\"STORE\"], \"evidenceUrl\": \"javascript:1\"}")
                .statusCode()).isEqualTo(400);

        HttpResponse<String> answer = browser.send("PUT", rights, """
                {"rights": ["STORE", "DISPLAY"], "rightsEndOn": "2027-12-31", "evidenceUrl": "https://example.com/letter"}
                """);
        assertThat(this.<List<String>>read(answer, "$.data[?(@.code == 'AMFI')].reviewer")).containsExactly("olivia");
        assertThat(jdbc.sql("SELECT can_store AND can_display AND NOT can_derive AND reviewed_on = '2026-12-24' "
                + "FROM data_provider WHERE code = 'AMFI'").query(Boolean.class).single()).isTrue();

        browser.send("PUT", rights, "{\"rights\": []}");
        HttpResponse<String> log = browser.send("GET", "/audit-log?size=1", null);
        assertThat(this.<List<String>>read(log, "$.data[0].details.before.rights")).containsExactly("STORE", "DISPLAY");
        assertThat(this.<List<String>>read(log, "$.data[0].details.after.rights")).isEmpty();
        assertThat(this.<String>read(log, "$.data[0].details.after.evidenceUrl")).isEqualTo("https://example.com/letter");
    }

    @Test
    void saysWhetherSettingsAreThereWithoutTheirValues() throws Exception {
        HttpResponse<String> answer = signedIn("victor").send("GET", "/providers", null);
        assertThat(this.<List<String>>read(answer, "$.data[?(@.code == 'NSE_SNAPSHOT15')].settings[*].state"))
                .containsExactly("SET", "FILE_NOT_READABLE", "PLACEHOLDER", "MISSING");
        assertThat(this.<List<String>>read(answer, "$.data[?(@.inUse == true)].code")).containsExactly("SYNTHETIC");
        assertThat(answer.body()).doesNotContain("nse-user-value", "key-value", "REPLACE_WITH", TOKEN, CODE_KEY);
    }

    @Test
    void theOverviewNamesWhatNeedsAttention() throws Exception {
        HttpResponse<String> answer = signedIn("victor").send("GET", "/overview", null);
        assertThat(this.<Boolean>read(answer, "$.demo")).isTrue();
        assertThat(this.<List<String>>read(answer, "$.problems[*].code"))
                .contains("NO_PRICES", "NO_PROVIDER", "NO_SOURCES");
        assertThat(this.<String>read(answer, "$.prices.provider")).isEqualTo("SYNTHETIC");
        assertThat(this.<Boolean>read(answer, "$.estimates.released")).isFalse();
    }

    @Test
    void listsRejectedData() throws Exception {
        jdbc.sql("""
                WITH run AS (INSERT INTO ingestion_run (job, provider_code, status, started_at, lease_until)
                             VALUES ('STOCK_PRICES', 'SYNTHETIC', 'SUCCEEDED', now(), now()) RETURNING id)
                INSERT INTO rejected_price SELECT 'SYNTHETIC', 'T9', 'UNKNOWN_SECURITY', '2026-12-24',
                    '2026-12-24T04:00Z', '2026-12-24T05:00Z', id FROM run
                """).update();
        Browser viewer = signedIn("victor");
        HttpResponse<String> answer = viewer.send("GET", "/rejected-data?kind=STOCK_PRICES", null);
        assertThat(this.<String>read(answer, "$.data[0].key")).isEqualTo("T9");
        assertThat(this.<String>read(answer, "$.data[0].reason")).isEqualTo("UNKNOWN_SECURITY");
        assertThat(this.<Integer>read(viewer.send("GET", "/rejected-data?kind=OFFICIAL_NAV", null),
                "$.page.totalElements")).isZero();
        assertThat(viewer.send("GET", "/rejected-data?kind=OTHER", null).statusCode()).isEqualTo(400);
    }

    @ParameterizedTest
    @CsvSource({"UPDATE admin_audit_entry SET actor = 'x'", "DELETE FROM admin_audit_entry", "TRUNCATE admin_audit_entry"})
    void nobodyCanChangeTheAuditLog(String sql) {
        assertThatThrownBy(() -> jdbc.sql(sql).update()).isInstanceOf(DataAccessException.class)
                .hasMessageContaining("can only be added to");
    }

    @ParameterizedTest
    @CsvSource({"SAVE, ab, OPERATOR, correct horse battery, USERNAME", "SAVE, token, OPERATOR, correct horse battery, USERNAME",
            "SAVE, olivia, ADMIN, correct horse battery, ROLE", "SAVE, olivia, VIEWER, too short pwd, PASSWORD",
            "SAVE, olivia, VIEWER, REPLACE_WITH_A_PASSWORD, PASSWORD", "DROP, olivia, VIEWER, correct horse battery, ACTION",
            "DISABLE, nobody, VIEWER, correct horse battery, USERNAME"})
    void theCommandRefusesBadInputWithoutRepeatingIt(
            String action, String username, String role, String password, String setting) {
        assertThatThrownBy(() -> command(action, username, role, password, CODE_SECRET))
                .hasMessageContaining("FUNDPULSE_ADMIN_ACCOUNT_" + setting)
                .hasMessageNotContaining(password).hasMessageNotContaining(CODE_SECRET);
    }

    @Test
    void theCommandNeedsOneTimeCodesWhereTheyAreRequired() {
        assertThatThrownBy(() -> command("SAVE", "olivia", "OPERATOR", PASSWORD, ""))
                .hasMessageContaining("CODE_SECRET");
        // An account from a time without this rule cannot get in either.
        accounts.save("older", Role.OPERATOR, signIns.hash(PASSWORD), null, clock.instant());
        assertThat(signIns.signIn("older", PASSWORD, "")).isEmpty();
    }

    private void command(String action, String username, String role, String password, String codeSecret) {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("FUNDPULSE_ADMIN_ACCOUNT_ACTION", action)
                .withProperty("FUNDPULSE_ADMIN_ACCOUNT_USERNAME", username)
                .withProperty("FUNDPULSE_ADMIN_ACCOUNT_ROLE", role)
                .withProperty("FUNDPULSE_ADMIN_ACCOUNT_PASSWORD", password)
                .withProperty("FUNDPULSE_ADMIN_ACCOUNT_CODE_SECRET", codeSecret);
        new AccountCommand(environment, accounts, signIns, secrets, settings, audit, transaction, clock).run(null);
    }

    private String code() {
        return OneTimeCode.at(OneTimeCode.readSecret(CODE_SECRET), clock.instant().getEpochSecond() / 30);
    }

    private Browser signedIn(String username) throws Exception {
        Browser browser = new Browser();
        assertThat(browser.signIn(username, PASSWORD, code()).statusCode()).isEqualTo(200);
        return browser;
    }

    private List<String> auditEntries() {
        return jdbc.sql("""
                        SELECT concat_ws(' ', actor, action, COALESCE(target, 'null'), outcome) FROM admin_audit_entry
                        WHERE id > :before ORDER BY id
                        """).param("before", auditBefore).query(String.class).list();
    }

    private HttpResponse<String> withToken(String method, String path, String token, String body) throws Exception {
        return http.send(request(method, path, body).header("Authorization", "Bearer " + token).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder request(String method, String path, String body) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/admin" + path))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
    }

    private <T> T read(HttpResponse<String> response, String path) {
        return JsonPath.read(response.body(), path);
    }

    /** Keeps cookies like a browser, and also sends the Secure ones over this local connection. */
    private class Browser {

        private final Map<String, String> cookies = new HashMap<>();
        private boolean sendsCsrfHeader = true;

        Browser without() {
            sendsCsrfHeader = false;
            return this;
        }

        HttpResponse<String> signIn(String username, String password, String code) throws Exception {
            send("GET", "/session", null);
            return send("POST", "/session", "{\"username\": \"%s\", \"password\": \"%s\", \"code\": \"%s\"}"
                    .formatted(username, password, code));
        }

        HttpResponse<String> send(String method, String path, String body) throws Exception {
            HttpRequest.Builder request = request(method, path, body);
            if (!cookies.isEmpty()) {
                request.header("Cookie", String.join("; ", cookies.entrySet().stream()
                        .map(cookie -> cookie.getKey() + "=" + cookie.getValue()).toList()));
            }
            if (sendsCsrfHeader && cookies.containsKey("XSRF-TOKEN")) {
                request.header("X-XSRF-TOKEN", cookies.get("XSRF-TOKEN"));
            }
            HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            for (String cookie : response.headers().allValues("Set-Cookie")) {
                String pair = cookie.split(";")[0];
                cookies.put(pair.substring(0, pair.indexOf('=')), pair.substring(pair.indexOf('=') + 1));
            }
            return response;
        }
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
