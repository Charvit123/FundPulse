package com.fundpulse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fundpulse.inav.domain.ClosingEstimateJob;
import com.fundpulse.inav.domain.EstimateJob;
import com.fundpulse.reconciliation.api.ReconciliationJob;
import com.fundpulse.reconciliation.api.ReconciliationJob.Result;
import com.fundpulse.reconciliation.api.ReconciliationJob.Run;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * From stored prices, holdings and NAVs over estimates to accuracy results, with invented funds. 24 December 2026 is a
 * Thursday, the trading day before it is the 23rd, and the next one is Monday the 28th. Rolled back after each test.
 */
@SpringBootTest(properties = {"fundpulse.market-data.provider=SYNTHETIC",
        "fundpulse.admin.token=" + AccuracyIntegrationTest.TOKEN})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import({TestDatabase.class, SyntheticPricesIntegrationTest.FixedTime.class})
@Transactional
@Sql({"/fixtures/fund-master.sql", "/fixtures/holdings.sql", "/fixtures/indicative-nav.sql"})
class AccuracyIntegrationTest {

    static final String TOKEN = "test-only-token-with-more-than-32-characters";

    private static final String ALL = "/api/v1/estimation-accuracy";
    private static final String FUND = "/api/v1/funds/DEMO-101/estimation-accuracy";
    private static final String END_OF_DAY = "2026-12-24T10:10:00Z";
    private static final String EVENING = "2026-12-24T15:15:00Z";
    private static final String NAV_OVERDUE = "2026-12-25T05:35:00Z";

    @Autowired
    EstimateJob estimates;
    @Autowired
    ClosingEstimateJob closing;
    @Autowired
    ReconciliationJob job;
    @Autowired
    MutableClock clock;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    MockMvc mvc;

    /** An estimate in the morning and the last one of the day, which says 0.3167%. */
    @BeforeEach
    void aDayWithTwoEstimates() {
        nav("2026-12-23", "50.1234");
        clock.set("2026-12-24T05:31:00Z");
        price("T1", "2026-12-24T05:15:00Z", "100", "104");
        price("T4", "2026-12-24T05:15:00Z", "200", "208");
        estimates.run();
        clock.set("2026-12-24T10:25:00Z");
        price("T1", END_OF_DAY, "100", "101");
        price("T4", END_OF_DAY, "200", "199");
        estimates.run();
        clock.set(EVENING);
    }

    /** 50.1234 x 1.0031666667 = 50.2821 against 50.3000. */
    @Test
    void comparesTheLastEstimateWithTheOfficialNavOfTheSameDay() throws Exception {
        nav("2026-12-24", "50.3000");
        Run run = job.run(null);
        assertThat(run.result()).isEqualTo(Result.SUCCEEDED);
        assertThat(run.compared()).isEqualTo(1);
        assertThat(run.excluded()).isZero();

        mvc.perform(get(FUND))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=60, public"))
                .andExpect(jsonPath("$.data.scope.estimateVersion").value("EQ-1"))
                .andExpect(jsonPath("$.data.scope.accuracyVersion").value("ACC-1"))
                .andExpect(jsonPath("$.data.scope.basis").value("LAST_INTRADAY"))
                .andExpect(jsonPath("$.data.scope.from").value("2026-09-24"))
                .andExpect(jsonPath("$.data.unavailableReason").value(nullValue()))
                .andExpect(jsonPath("$.data.results", hasSize(1)))
                .andExpect(jsonPath("$.data.results[0].date").value("2026-12-24"))
                .andExpect(jsonPath("$.data.results[0].exclusionReason").value(nullValue()))
                .andExpect(jsonPath("$.data.results[0].valuationAt").value(END_OF_DAY))
                .andExpect(jsonPath("$.data.results[0].comparison.indicativeNav").value("50.2821"))
                .andExpect(jsonPath("$.data.results[0].comparison.officialNav").value("50.3000"))
                .andExpect(jsonPath("$.data.results[0].comparison.baseNav").value("50.1234"))
                .andExpect(jsonPath("$.data.results[0].comparison.baseNavDate").value("2026-12-23"))
                .andExpect(jsonPath("$.data.results[0].comparison.estimatedChangePercent").value("0.3167"))
                .andExpect(jsonPath("$.data.results[0].comparison.officialChangePercent").value("0.3523"))
                .andExpect(jsonPath("$.data.results[0].comparison.signedError").value("-0.0179"))
                .andExpect(jsonPath("$.data.results[0].comparison.absoluteError").value("0.0179"))
                .andExpect(jsonPath("$.data.results[0].comparison.errorPercent").value("-0.0356"))
                .andExpect(jsonPath("$.data.results[0].comparison.noChangeErrorPercent").value("-0.3511"))
                .andExpect(jsonPath("$.data.results[0].comparison.coveragePercent").value("94.7368"))
                .andExpect(jsonPath("$.data.results[0].comparison.portfolioDate").value("2026-11-30"))
                .andExpect(jsonPath("$.data.results[0].comparison.portfolioAgeDays").value(24))
                // One day is shown, but nothing is concluded from it.
                .andExpect(jsonPath("$.data.summary.days").value(1))
                .andExpect(jsonPath("$.data.summary.requiredDays").value(20))
                .andExpect(jsonPath("$.data.summary.statistics").value(nullValue()))
                .andExpect(jsonPath("$.meta.demo").value(true))
                .andExpect(jsonPath("$.meta.disclaimerCode").value("INAV_STANDARD"));
    }

    @Test
    void waitsForTheNavAndNamesItWhenItIsOverdue() throws Exception {
        assertThat(job.run(null).excluded()).isZero();
        mvc.perform(get(FUND)).andExpect(jsonPath("$.data.unavailableReason").value("NO_RESULTS"));

        clock.set(NAV_OVERDUE);
        // The fund of the other fund house has no portfolio. Both funds and both kinds of estimate are excluded.
        assertThat(job.run(null).excluded()).isEqualTo(4);
        mvc.perform(get(FUND))
                .andExpect(jsonPath("$.data.results[0].exclusionReason").value("NO_OFFICIAL_NAV"))
                .andExpect(jsonPath("$.data.results[0].comparison").value(nullValue()))
                .andExpect(jsonPath("$.data.summary.excluded").value(1));
        mvc.perform(get(ALL))
                .andExpect(jsonPath("$.data.summary.comparisons").value(0))
                .andExpect(jsonPath("$.data.exclusions[*].reason",
                        containsInAnyOrder("NO_OFFICIAL_NAV", "ESTIMATE_WITHHELD")))
                .andExpect(jsonPath("$.data.days[0].medianAbsoluteErrorPercent").value(nullValue()));

        nav("2026-12-24", "50.3000");
        assertThat(job.run(null).compared()).isEqualTo(1);
        mvc.perform(get(FUND)).andExpect(jsonPath("$.data.results[0].comparison.errorPercent").value("-0.0356"));
        assertThat(revisions()).isEqualTo(2);
    }

    @Test
    void keepsTheEarlierResultWhenANavIsCorrected() throws Exception {
        nav("2026-12-24", "50.3000");
        job.run(null);
        Run again = job.run(null);
        assertThat(again.compared() + again.excluded()).isZero();
        assertThat(revisions()).isEqualTo(1);

        jdbc.sql("UPDATE official_nav SET nav = 50.4, source_text = '50.4000' WHERE nav_date = '2026-12-24'").update();
        assertThat(job.run(null).compared()).isEqualTo(1);
        // (50.2821 - 50.4) / 50.4
        mvc.perform(get(FUND)).andExpect(jsonPath("$.data.results", hasSize(1)))
                .andExpect(jsonPath("$.data.results[0].comparison.errorPercent").value("-0.2339"));
        assertThat(jdbc.sql("SELECT official_nav FROM accuracy_result WHERE NOT is_current").query(BigDecimal.class)
                .single()).isEqualByComparingTo("50.3");

        // A source that is gone for a while does not turn a comparison into an excluded day, but hides it.
        jdbc.sql("UPDATE data_provider SET can_derive = FALSE WHERE code = 'ALPHA_PORTFOLIOS'").update();
        clock.set(NAV_OVERDUE);
        job.run(null);
        mvc.perform(get(FUND)).andExpect(jsonPath("$.data.unavailableReason").value("NOT_PERMITTED"))
                .andExpect(jsonPath("$.data.results", empty()));
        jdbc.sql("UPDATE data_provider SET can_derive = TRUE WHERE code = 'ALPHA_PORTFOLIOS'").update();
        mvc.perform(get(FUND)).andExpect(jsonPath("$.data.results[0].comparison.errorPercent").value("-0.2339"));
    }

    /** The morning had an estimate, but it is never used in place of the last one. */
    @Test
    void doesNotFallBackToAnEarlierEstimate() throws Exception {
        nav("2026-12-24", "50.3000");
        jdbc.sql("DELETE FROM estimate_holding").update();
        jdbc.sql("DELETE FROM portfolio_estimate WHERE valuation_time = '2026-12-24T10:10Z'").update();
        clock.set(NAV_OVERDUE);
        job.run(null);
        mvc.perform(get(FUND)).andExpect(jsonPath("$.data.results[0].exclusionReason").value("ESTIMATE_NOT_NEAR_CLOSE"));
    }

    @Test
    void saysWhyTheLastEstimateWasWithheld() throws Exception {
        nav("2026-12-24", "50.3000");
        jdbc.sql("""
                UPDATE portfolio_estimate SET status = 'WITHHELD', withheld_reason = 'LOW_COVERAGE', movement = NULL
                WHERE valuation_time = '2026-12-24T10:10Z' AND movement IS NOT NULL
                """).update();
        clock.set(NAV_OVERDUE);
        job.run(null);
        mvc.perform(get(FUND)).andExpect(jsonPath("$.data.results[0].exclusionReason").value("ESTIMATE_WITHHELD"))
                .andExpect(jsonPath("$.data.results[0].withheldReason").value("LOW_COVERAGE"));
    }

    /** A NAV of another day is never used, on either side. */
    @Test
    void needsTheNavOfExactlyTheDayBefore() throws Exception {
        nav("2026-12-24", "50.3000");
        jdbc.sql("UPDATE official_nav SET nav_date = '2026-12-22' WHERE nav_date = '2026-12-23'").update();
        clock.set(NAV_OVERDUE);
        job.run(null);
        mvc.perform(get(FUND)).andExpect(jsonPath("$.data.results[0].exclusionReason").value("NO_BASE_NAV"));
    }

    /** Closes of 102 and 198 give 50% x 2% - 40% x 1% = 0.6%, and 95 / 90 of it is 0.6333%. */
    @Test
    void comparesTheEstimateFromOfficialClosesSeparately() throws Exception {
        nav("2026-12-24", "50.3000");
        assertThat(closing.run()).isEqualTo(ClosingEstimateJob.Result.NO_CLOSES);
        close("T1", "2026-12-23", "100");
        close("T4", "2026-12-23", "200");
        close("T1", "2026-12-24", "102");
        close("T4", "2026-12-24", "198");
        assertThat(closing.run()).isEqualTo(ClosingEstimateJob.Result.SUCCEEDED);
        assertThat(closing.run()).isEqualTo(ClosingEstimateJob.Result.UP_TO_DATE);
        assertThat(job.run(null).compared()).isEqualTo(2);

        // 50.1234 x 1.0063333333 = 50.4408
        mvc.perform(get(FUND).param("basis", "OFFICIAL_CLOSE"))
                .andExpect(jsonPath("$.data.results[0].comparison.estimatedChangePercent").value("0.6333"))
                .andExpect(jsonPath("$.data.results[0].comparison.indicativeNav").value("50.4408"))
                .andExpect(jsonPath("$.data.results[0].comparison.signedError").value("0.1408"));
        mvc.perform(get(FUND))
                .andExpect(jsonPath("$.data.results[0].comparison.indicativeNav").value("50.2821"));
        // The estimate that visitors see is not touched.
        mvc.perform(get("/api/v1/funds/DEMO-101/indicative-nav"))
                .andExpect(jsonPath("$.data.estimate.estimatedMovement.changePercent").value("0.3167"));
    }

    /** Later, a newer portfolio could be used that nobody had on that day. */
    @Test
    void makesNoEstimateFromClosesAfterTheNextOpening() {
        close("T1", "2026-12-24", "102");
        close("T4", "2026-12-24", "198");
        clock.set("2026-12-24T09:00:00Z");
        assertThat(closing.run()).isEqualTo(ClosingEstimateJob.Result.MARKET_OPEN);
        clock.set("2026-12-28T03:45:00Z");
        assertThat(closing.run()).isEqualTo(ClosingEstimateJob.Result.MARKET_OPEN);
        // Before the opening on Monday, Thursday is still the last finished day.
        clock.set("2026-12-28T03:44:00Z");
        assertThat(closing.run()).isEqualTo(ClosingEstimateJob.Result.SUCCEEDED);
        assertThat(jdbc.sql("SELECT DISTINCT trade_date FROM closing_estimate").query(LocalDate.class).single())
                .isEqualTo("2026-12-24");
    }

    /** Errors of 0.01% to 0.20% on 20 days, while the NAV moved by 0.10% on each. */
    @Test
    void givesStatisticsFromTwentyDaysOn() throws Exception {
        nav("2026-12-24", "50.3000");
        job.run(null);
        jdbc.sql("DELETE FROM accuracy_result").update();
        history(19);
        mvc.perform(get(ALL)).andExpect(jsonPath("$.data.summary.statistics").value(nullValue()))
                .andExpect(jsonPath("$.data.days", hasSize(19)));
        jdbc.sql("DELETE FROM accuracy_result").update();
        history(20);

        mvc.perform(get(ALL))
                .andExpect(jsonPath("$.data.summary.comparisons").value(20))
                .andExpect(jsonPath("$.data.summary.funds").value(1))
                .andExpect(jsonPath("$.data.summary.statistics.absoluteError.medianPercent").value("0.1050"))
                .andExpect(jsonPath("$.data.summary.statistics.absoluteError.meanPercent").value("0.1050"))
                .andExpect(jsonPath("$.data.summary.statistics.absoluteError.percentile95Percent").value("0.1900"))
                .andExpect(jsonPath("$.data.summary.statistics.absoluteError.largestPercent").value("0.2000"))
                .andExpect(jsonPath("$.data.summary.statistics.noChangeError.medianPercent").value("0.1000"))
                .andExpect(jsonPath("$.data.summary.statistics.closerThanNoChangePercent").value("45.0000"))
                .andExpect(jsonPath("$.data.summary.statistics.averageCoveragePercent").value("96.0000"))
                .andExpect(jsonPath("$.data.groups[*].group", contains("COVERAGE_COMPLETE", "PORTFOLIO_UP_TO_15_DAYS")))
                .andExpect(jsonPath("$.data.categories[*].code", contains("equity-large-cap")));
        mvc.perform(get(ALL + "/funds"))
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.data[0].schemeCode").value("DEMO-101"))
                .andExpect(jsonPath("$.data[0].fundName").value("Alpha Large Cap Fund"))
                .andExpect(jsonPath("$.data[0].summary.statistics.absoluteError.medianPercent").value("0.1050"));
        mvc.perform(get(ALL).param("category", "debt-liquid"))
                .andExpect(jsonPath("$.data.unavailableReason").value("NO_RESULTS"));
        // Another version is a separate record.
        jdbc.sql("INSERT INTO estimate_method (version) VALUES ('EQ-0')").update();
        jdbc.sql("UPDATE accuracy_result SET method_version = 'EQ-0' WHERE trade_date <= '2026-12-10'").update();
        mvc.perform(get(ALL)).andExpect(jsonPath("$.data.scope.estimateVersions", contains("EQ-0", "EQ-1")))
                .andExpect(jsonPath("$.data.summary.comparisons").value(14));
        mvc.perform(get(ALL).param("method", "EQ-0")).andExpect(jsonPath("$.data.summary.comparisons").value(6));
    }

    /** Real results stay hidden until the release, but an operator needs them to decide about it. */
    @Test
    void hidesResultsFromRealDataUntilTheRelease() throws Exception {
        nav("2026-12-24", "50.3000");
        job.run(null);
        jdbc.sql("""
                UPDATE data_provider SET synthetic = FALSE, evidence_url = 'test', reviewed_by = 'test',
                       reviewed_on = '2026-12-24' WHERE code IN ('SYNTHETIC', 'ALPHA_PORTFOLIOS', 'TEST_FUNDS')
                """).update();
        for (String address : new String[] {ALL, FUND}) {
            mvc.perform(get(address)).andExpect(jsonPath("$.data.unavailableReason").value("NOT_RELEASED"))
                    .andExpect(jsonPath("$.data.summary.comparisons").value(0));
        }
        mvc.perform(get(ALL + "/funds")).andExpect(jsonPath("$.data", empty()));

        String operator = "/api/v1/admin/estimation-accuracy";
        mvc.perform(get(operator)).andExpect(status().isUnauthorized());
        mvc.perform(get(operator).header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.releaseCheck.released").value(false))
                .andExpect(jsonPath("$.data.releaseCheck.days").value(1))
                .andExpect(jsonPath("$.data.releaseCheck.requiredDays").value(60))
                .andExpect(jsonPath("$.data.releaseCheck.enoughDays").value(false))
                .andExpect(jsonPath("$.data.releaseCheck.medianBeatsNoChange").value(nullValue()))
                .andExpect(jsonPath("$.data.accuracy.summary.comparisons").value(1));

        jdbc.sql("UPDATE estimate_method SET released_on = '2026-12-24', released_by = 'test', evidence_url = 'test'")
                .update();
        mvc.perform(get(FUND)).andExpect(jsonPath("$.data.results", hasSize(1)))
                .andExpect(jsonPath("$.meta.demo").value(false));
    }

    @Test
    void saysWhyAPlanHasNoAccuracy() throws Exception {
        mvc.perform(get("/api/v1/funds/DEMO-102/estimation-accuracy"))
                .andExpect(jsonPath("$.data.unavailableReason").value("PAYOUT_DATA_MISSING"));
        mvc.perform(get("/api/v1/funds/DEMO-201/estimation-accuracy"))
                .andExpect(jsonPath("$.data.unavailableReason").value("CATEGORY_NOT_SUPPORTED"));
        mvc.perform(get("/api/v1/funds/DEMO-999/estimation-accuracy")).andExpect(status().isNotFound());
        mvc.perform(get(ALL)).andExpect(jsonPath("$.data.unavailableReason").value("NO_RESULTS"));
    }

    @Test
    void validatesInput() throws Exception {
        for (String[] wrong : new String[][] {{"period", "2Y"}, {"basis", "BEST"}, {"method", "EQ-9"},
                {"category", "Large Cap"}}) {
            mvc.perform(get(ALL).param(wrong[0], wrong[1])).andExpect(status().isBadRequest());
        }
        mvc.perform(get(ALL + "/funds").param("size", "101")).andExpect(status().isBadRequest());
        mvc.perform(post(ALL)).andExpect(status().isForbidden());
    }

    @Test
    void letsOnlyAnOperatorStartARun() throws Exception {
        nav("2026-12-24", "50.3000");
        String runs = "/api/v1/admin/reconciliation-runs";
        mvc.perform(post(runs)).andExpect(status().isForbidden());
        mvc.perform(post(runs).header("Authorization", "Bearer " + TOKEN).param("from", "2026-12-08"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCEEDED"))
                .andExpect(jsonPath("$.from").value("2026-12-08"))
                .andExpect(jsonPath("$.to").value("2026-12-24"))
                .andExpect(jsonPath("$.compared").value(1));
        for (String from : new String[] {"2026-12-25", "2025-12-22", "soon"}) {
            mvc.perform(post(runs).header("Authorization", "Bearer " + TOKEN).param("from", from))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void twoRunsNeverOverlap() {
        jdbc.sql("""
                INSERT INTO reconciliation_run (status, started_by, from_date, to_date, started_at, lease_until)
                VALUES ('RUNNING', 'SCHEDULE', '2026-12-24', '2026-12-24', '2026-12-24T15:12Z', '2026-12-24T15:17Z')
                """).update();
        assertThat(job.run(null).result()).isEqualTo(Result.ALREADY_RUNNING);
        clock.set("2026-12-24T15:17:01Z");
        assertThat(job.run(null).result()).isEqualTo(Result.SUCCEEDED);
    }

    /** The day counts only an hour after its end, when a delayed feed has delivered everything. */
    @Test
    void leavesADayAloneUntilItsPricesAreComplete() {
        nav("2026-12-24", "50.3000");
        clock.set("2026-12-24T11:09:00Z");
        assertThat(job.run(null).to()).isEqualTo("2026-12-23");
        clock.set("2026-12-24T11:10:00Z");
        assertThat(job.run(null).compared()).isEqualTo(1);
    }

    /** Invented results of consecutive calendar days up to 24 December, stored directly. */
    private void history(int days) {
        jdbc.sql("""
                        INSERT INTO accuracy_result (scheme_plan_id, trade_date, estimate_basis, method_version,
                            accuracy_version, revision, is_current, represents_fund, reconciled_at, reconciliation_run_id,
                            base_nav_date, base_nav, base_provider_code, official_nav, official_provider_code,
                            indicative_nav, movement, official_change, signed_error, percentage_error, no_change_error,
                            valuation_time, estimate_status, coverage, weight_basis, disclosed_on, priced_holdings,
                            unpriced_holdings, price_provider_code, disclosure_provider_code)
                        SELECT p.id, DATE '2026-12-25' - n, 'LAST_INTRADAY', 'EQ-1', 'ACC-1', 1, TRUE, TRUE, now(),
                               (SELECT max(id) FROM reconciliation_run), DATE '2026-12-24' - n, 100, 'TEST_FUNDS', 100,
                               'TEST_FUNDS', 100, 0, 0, 0, n * 0.0001, 0.001, now(), 'COMPLETE', 0.96, 'UPDATED',
                               DATE '2026-12-20' - n, 2, 0, 'SYNTHETIC', 'ALPHA_PORTFOLIOS'
                        FROM scheme_plan p, generate_series(1, :days) AS n WHERE p.scheme_code = 'DEMO-101'
                        """)
                .param("days", days).update();
    }

    private long revisions() {
        return jdbc.sql("""
                        SELECT count(*) FROM accuracy_result r JOIN scheme_plan p ON p.id = r.scheme_plan_id
                        WHERE p.scheme_code = 'DEMO-101' AND r.estimate_basis = 'LAST_INTRADAY'
                        """).query(Long.class).single();
    }

    private void price(String token, String at, String previousClose, String price) {
        jdbc.sql("""
                        INSERT INTO stock_price (security_id, interval_start, trade_date, source_time, last_price,
                                                 previous_close, received_at, ingestion_run_id)
                        SELECT id, :at::TIMESTAMPTZ, (:at::TIMESTAMPTZ AT TIME ZONE 'Asia/Kolkata')::DATE,
                               :at::TIMESTAMPTZ, :price, :close, :at::TIMESTAMPTZ, (SELECT max(id) FROM ingestion_run)
                        FROM security WHERE provider_token = :token AND provider_code = 'SYNTHETIC'
                        """)
                .param("at", at).param("price", new BigDecimal(price)).param("close", new BigDecimal(previousClose))
                .param("token", token).update();
        jdbc.sql("""
                        INSERT INTO price_feed_state (provider_code, trade_date, prices_as_of, received_at)
                        VALUES ('SYNTHETIC', (:at::TIMESTAMPTZ AT TIME ZONE 'Asia/Kolkata')::DATE, :at::TIMESTAMPTZ,
                                :at::TIMESTAMPTZ)
                        ON CONFLICT (provider_code) DO UPDATE
                        SET trade_date = excluded.trade_date, prices_as_of = excluded.prices_as_of
                        """)
                .param("at", at).update();
    }

    private void close(String token, String day, String price) {
        jdbc.sql("""
                        INSERT INTO stock_daily_price (security_id, trade_date, close_price, received_at, ingestion_run_id)
                        SELECT id, :day, :price, now(), (SELECT max(id) FROM ingestion_run)
                        FROM security WHERE provider_token = :token AND provider_code = 'SYNTHETIC'
                        """)
                .param("day", LocalDate.parse(day)).param("price", new BigDecimal(price)).param("token", token).update();
    }

    private void nav(String day, String value) {
        jdbc.sql("""
                        INSERT INTO official_nav (scheme_plan_id, nav_date, revision, nav, source_text, is_current,
                                                  large_change, provider_code, received_at, ingestion_run_id)
                        SELECT id, :day, 1, :nav, :text, TRUE, FALSE, 'TEST_FUNDS', now(),
                               (SELECT max(id) FROM ingestion_run)
                        FROM scheme_plan WHERE scheme_code = 'DEMO-101'
                        """)
                .param("day", LocalDate.parse(day)).param("nav", new BigDecimal(value)).param("text", value).update();
    }
}
