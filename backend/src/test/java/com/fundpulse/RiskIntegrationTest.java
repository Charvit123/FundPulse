package com.fundpulse;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * From stored NAVs, benchmark levels and rates to the risk APIs. The fund's NAV is 102 on every second Friday and 100 on
 * the others, the benchmark is at 202 and 200. The expected figures come from a separate calculation outside this
 * project. All data is invented and rolled back after each test.
 */
@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import({TestDatabase.class, SyntheticPricesIntegrationTest.FixedTime.class})
@Transactional
@Sql("/fixtures/fund-master.sql")
class RiskIntegrationTest {

    private static final String RISK = "/api/v1/funds/DEMO-101/risk-metrics";

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    EntityManager entities;
    @Autowired
    MutableClock clock;

    @BeforeEach
    void rightsAndTime() {
        clock.set("2026-12-24T15:30:00Z");
        jdbc.sql("UPDATE data_provider SET can_derive = TRUE WHERE code = 'TEST_FUNDS'").update();
        jdbc.sql("""
                INSERT INTO ingestion_run (job, provider_code, status, started_at, lease_until)
                VALUES ('TEST_FIXTURE', 'TEST_FUNDS', 'SUCCEEDED', now(), now())
                """).update();
        navs("DEMO-101", 156, 102);
    }

    /** As it is today: no benchmark levels and no risk-free rate. */
    @Test
    void showsOnlyWhatOfficialNavsAllow() throws Exception {
        mvc.perform(get(RISK))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=60, public"))
                .andExpect(jsonPath("$.data.assumptions.methodologyVersion").value("RISK-1"))
                .andExpect(jsonPath("$.data.assumptions.returnFrequency").value("WEEKLY"))
                .andExpect(jsonPath("$.data.assumptions.periodsPerYear").value(52))
                .andExpect(jsonPath("$.data.assumptions.riskFreeRateName").value(nullValue()))
                .andExpect(jsonPath("$.data.plan.benchmark").value("Demo 100 TRI"))
                .andExpect(jsonPath("$.data.plan.benchmarkAvailable").value(false))
                .andExpect(jsonPath("$.data.plan.periods[*].period", contains("1Y", "3Y", "5Y")))
                .andExpect(jsonPath("$.data.plan.periods[1].startDate").value("2023-12-22"))
                .andExpect(jsonPath("$.data.plan.periods[1].endDate").value("2026-12-18"))
                .andExpect(jsonPath("$.data.plan.periods[1].metrics[*].metric", contains("STANDARD_DEVIATION",
                        "MAXIMUM_DRAWDOWN", "SHARPE_RATIO", "SORTINO_RATIO", "ALPHA", "BETA", "TRACKING_ERROR")))
                .andExpect(jsonPath("$.data.plan.periods[0].metrics[0].value").value("14.4201"))
                .andExpect(jsonPath("$.data.plan.periods[1].metrics[0].value").value("14.3268"))
                .andExpect(jsonPath("$.data.plan.periods[1].metrics[0].observations").value(156))
                // 100 / 102 - 1
                .andExpect(jsonPath("$.data.plan.periods[1].metrics[1].value").value("-1.9608"))
                .andExpect(jsonPath("$.data.plan.periods[1].metrics[*].unavailableReason", contains(null, null,
                        "RISK_FREE_RATE_MISSING", "RISK_FREE_RATE_MISSING", "BENCHMARK_DATA_MISSING",
                        "BENCHMARK_DATA_MISSING", "BENCHMARK_DATA_MISSING")))
                .andExpect(jsonPath("$.data.plan.periods[2].metrics[0].unavailableReason")
                        .value("NOT_ENOUGH_HISTORY"))
                .andExpect(jsonPath("$.meta.disclaimerCode").value("PAST_PERFORMANCE"))
                .andExpect(jsonPath("$.meta.demo").value(true));
        // The comparison must show the same figures.
        mvc.perform(get("/api/v1/funds/compare?schemeCodes=DEMO-101,DEMO-401&fields=RISK"))
                .andExpect(jsonPath("$.data.riskMethodologyVersion").value("RISK-1"))
                .andExpect(jsonPath("$.data.funds[0].risk.periods[1].standardDeviationPercent").value("14.3268"))
                .andExpect(jsonPath("$.data.funds[0].risk.periods[1].maximumDrawdownPercent").value("-1.9608"))
                .andExpect(jsonPath("$.data.funds[1].risk.unavailableReason").value("NO_NAV"));
    }

    @Test
    void calculatesTheOthersOnceTheirSeriesAreLoaded() throws Exception {
        levels();
        rates();
        expectMetrics(1, "14.3268", "-1.9608", "-0.2908", "-0.3965", "5.6424", "1.9902", "7.1283")
                .andExpect(jsonPath("$.data.assumptions.riskFreeRateName").value("Test bill 91 days"))
                .andExpect(jsonPath("$.data.plan.benchmarkAvailable").value(true))
                .andExpect(jsonPath("$.meta.sources[*].name", contains("Test fixture", "Test index and rates")));
        expectMetrics(0, "14.4201", "-1.9608", null, null, null, "1.9902", "7.1747")
                .andExpect(jsonPath("$.data.plan.periods[0].metrics[2].unavailableReason").value("PERIOD_TOO_SHORT"));

        // Both may still be shown, but nothing may be calculated from them.
        jdbc.sql("UPDATE data_provider SET can_derive = FALSE WHERE code = 'TEST_REFERENCE'").update();
        expectMetrics(1, "14.3268", "-1.9608", null, null, null, null, null)
                .andExpect(jsonPath("$.data.assumptions.riskFreeRateName").value(nullValue()))
                .andExpect(jsonPath("$.meta.sources[*].name", contains("Test fixture")));
    }

    @Test
    void comparesPlansOverTheSameWeeksAndSaysWhatDiffers() throws Exception {
        navs("DEMO-401", 60, 101);
        mvc.perform(get("/api/v1/funds/risk-metrics?schemeCodes=DEMO-401,DEMO-102,DEMO-101&period=1Y"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.plans[*].schemeCode", contains("DEMO-401", "DEMO-102", "DEMO-101")))
                .andExpect(jsonPath("$.data.plans[1].unavailableReason").value("PAYOUT_DATA_MISSING"))
                .andExpect(jsonPath("$.data.plans[1].periods", empty()))
                .andExpect(jsonPath("$.data.plans[0].periods[0].metrics[0].value").isNotEmpty())
                .andExpect(jsonPath("$.data.plans[0].periods[0].metrics[5].unavailableReason")
                        .value("BENCHMARK_UNKNOWN"))
                .andExpect(jsonPath("$.data.plans[2].periods[0].metrics[0].value").value("14.4201"))
                .andExpect(jsonPath("$.data.warnings", empty()));

        jdbc.sql("UPDATE scheme_plan SET plan_type = 'REGULAR' WHERE scheme_code = 'DEMO-401'").update();
        jdbc.sql("UPDATE scheme SET category_id = NULL WHERE name = 'beta Small & Mid Fund'").update();
        jdbc.sql("UPDATE official_nav SET large_change = TRUE WHERE nav_date = '2026-12-11'").update();
        // Otherwise the test's own transaction would still have the old rows.
        entities.clear();
        mvc.perform(get("/api/v1/funds/risk-metrics?schemeCodes=DEMO-401,DEMO-101&period=1Y"))
                .andExpect(jsonPath("$.data.warnings",
                        containsInAnyOrder("DIFFERENT_CATEGORIES", "DIFFERENT_PLANS", "LARGE_NAV_CHANGE")));
        // Over three years only one of them has figures, so nothing is compared.
        mvc.perform(get("/api/v1/funds/risk-metrics?schemeCodes=DEMO-401,DEMO-101"))
                .andExpect(jsonPath("$.data.warnings", contains("LARGE_NAV_CHANGE")));
    }

    @Test
    void givesTheFallOfEachDay() throws Exception {
        mvc.perform(get(RISK + "/drawdown?period=1Y"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.available").value(true))
                .andExpect(jsonPath("$.data.maximumDrawdown.percent").value("-1.9608"))
                .andExpect(jsonPath("$.data.falls.length()").value(53))
                .andExpect(jsonPath("$.data.falls[52].navDate").value("2026-12-18"));
        mvc.perform(get(RISK + "/drawdown?period=5Y"))
                .andExpect(jsonPath("$.data.available").value(false))
                .andExpect(jsonPath("$.data.falls", empty()));
        mvc.perform(get("/api/v1/funds/DEMO-102/risk-metrics/drawdown"))
                .andExpect(jsonPath("$.data.available").value(false));
    }

    @Test
    void calculatesNothingWithoutTheRightToDerive() throws Exception {
        jdbc.sql("UPDATE data_provider SET can_derive = FALSE").update();
        mvc.perform(get(RISK))
                .andExpect(jsonPath("$.data.plan.unavailableReason").value("NOT_PERMITTED"))
                .andExpect(jsonPath("$.data.plan.periods", empty()));
        mvc.perform(get(RISK + "/drawdown")).andExpect(jsonPath("$.data.falls", empty()));
    }

    @Test
    void refusesInvalidRequestsAndHiddenFunds() throws Exception {
        for (String address : new String[]{RISK + "/drawdown?period=2Y",
                "/api/v1/funds/risk-metrics?schemeCodes=DEMO-101&period=MAX", "/api/v1/funds/risk-metrics",
                "/api/v1/funds/risk-metrics?schemeCodes=bad_code", "/api/v1/funds/bad_code/risk-metrics"}) {
            mvc.perform(get(address)).andExpect(status().isBadRequest());
        }
        for (String code : new String[]{"DEMO-999", "DEMO-503"}) {
            mvc.perform(get("/api/v1/funds/" + code + "/risk-metrics")).andExpect(status().isNotFound());
            mvc.perform(get("/api/v1/funds/" + code + "/risk-metrics/drawdown")).andExpect(status().isNotFound());
        }
    }

    /** 5.25 instead of 0.0525 would make every ratio wrong. */
    @Test
    void refusesARateEnteredAsAPercentage() {
        rates();
        assertThatThrownBy(() -> jdbc.sql("INSERT INTO risk_free_rate VALUES ('TEST', '2026-12-23', 5.25)").update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private ResultActions expectMetrics(int period, String... values) throws Exception {
        return mvc.perform(get(RISK))
                .andExpect(jsonPath("$.data.plan.periods[" + period + "].metrics[*].value", contains(values)));
    }

    /** On Fridays up to 18 December 2026. The value is 100 in that week and the other one in the week before. */
    private void navs(String code, int weeks, int other) {
        jdbc.sql("""
                        INSERT INTO official_nav (scheme_plan_id, nav_date, revision, nav, source_text, is_current,
                                                  large_change, provider_code, received_at, ingestion_run_id)
                        SELECT p.id, DATE '2026-12-18' - 7 * week, 1, v.nav, v.nav::TEXT, TRUE, FALSE, 'TEST_FUNDS',
                               now(), (SELECT max(id) FROM ingestion_run)
                        FROM scheme_plan p, generate_series(0, :weeks) AS week,
                             LATERAL (SELECT CASE week % 2 WHEN 0 THEN 100 ELSE :other END AS nav) v
                        WHERE p.scheme_code = :code
                        """)
                .param("weeks", weeks).param("other", other).param("code", code).update();
    }

    private void levels() {
        referenceSource();
        jdbc.sql("""
                INSERT INTO benchmark_total_return_level (benchmark_id, level_date, level, provider_code)
                SELECT b.id, DATE '2026-12-18' - 7 * week, CASE week % 2 WHEN 0 THEN 200 ELSE 202 END, 'TEST_REFERENCE'
                FROM benchmark b, generate_series(0, 156) AS week WHERE b.name = 'Demo 100 TRI'
                """).update();
    }

    /** 5.2% a year, every Wednesday. */
    private void rates() {
        referenceSource();
        jdbc.sql("INSERT INTO risk_free_series VALUES ('TEST', 'Test bill 91 days', 'TEST_REFERENCE', TRUE)").update();
        jdbc.sql("INSERT INTO risk_free_rate SELECT 'TEST', DATE '2026-12-16' - 7 * week, 0.052 "
                + "FROM generate_series(0, 157) AS week").update();
    }

    private void referenceSource() {
        jdbc.sql("""
                INSERT INTO data_provider (code, name, synthetic, can_store, can_display, can_derive)
                VALUES ('TEST_REFERENCE', 'Test index and rates', TRUE, TRUE, TRUE, TRUE) ON CONFLICT DO NOTHING
                """).update();
    }
}
