package com.fundpulse;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** From stored NAVs to the performance API, with invented funds and values. Rolled back after each test. */
@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import({TestDatabase.class, SyntheticPricesIntegrationTest.FixedTime.class})
@Transactional
@Sql("/fixtures/fund-master.sql")
class PerformanceIntegrationTest {

    /** Direct Growth, large cap. */
    private static final String FUND = "DEMO-101";
    /** Direct Growth, large cap, of another fund house. */
    private static final String OTHER = "DEMO-401";

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    MutableClock clock;

    @BeforeEach
    void rightsAndTime() {
        clock.set("2026-12-24T15:30:00Z");
        jdbc.sql("UPDATE data_provider SET can_derive = TRUE WHERE code = 'TEST_FUNDS'").update();
        jdbc.sql("""
                INSERT INTO ingestion_run (job, provider_code, status, started_at, lease_until)
                VALUES ('OFFICIAL_NAV', 'TEST_FUNDS', 'SUCCEEDED', now(), now())
                """).update();
    }

    @Test
    void showsEachPeriodWithItsDatesAndNavs() throws Exception {
        // 24 December 2023 was a Sunday.
        store(FUND, "2023-12-22 20.00", "2025-12-24 25", "2026-12-17 24", "2026-12-23 23.7624", "2026-12-24 24.00");

        performance(FUND)
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=60, public"))
                .andExpect(jsonPath("$.data.methodologyVersion").value("PERF-1"))
                .andExpect(jsonPath("$.data.firstNavDate").value("2023-12-22"))
                .andExpect(jsonPath("$.data.endDate").value("2026-12-24"))
                .andExpect(jsonPath("$.data.unavailableReason").value(nullValue()))
                .andExpect(jsonPath("$.data.periods[*].period", contains(
                        "1D", "1W", "1M", "3M", "6M", "1Y", "3Y", "5Y", "10Y", "SINCE_FIRST_NAV")))
                // 24 / 23.7624 = 1.00999899
                .andExpect(jsonPath("$.data.periods[0].returnPercent").value("0.9999"))
                .andExpect(jsonPath("$.data.periods[1].returnPercent").value("0.0000"))
                .andExpect(jsonPath("$.data.periods[2].unavailableReason").value("NO_NAV_NEAR_START"))
                .andExpect(jsonPath("$.data.periods[5].returnPercent").value("-4.0000"))
                .andExpect(jsonPath("$.data.periods[5].annualisedReturnPercent").value(nullValue()))
                .andExpect(jsonPath("$.data.periods[6].targetStartDate").value("2023-12-24"))
                .andExpect(jsonPath("$.data.periods[6].startNav.navDate").value("2023-12-22"))
                .andExpect(jsonPath("$.data.periods[6].startNav.value").value("20.00"))
                .andExpect(jsonPath("$.data.periods[6].days").value(1098))
                .andExpect(jsonPath("$.data.periods[6].returnPercent").value("20.0000"))
                .andExpect(jsonPath("$.data.periods[6].annualisedReturnPercent").value("6.2482"))
                .andExpect(jsonPath("$.data.periods[7].unavailableReason").value("NOT_ENOUGH_HISTORY"))
                .andExpect(jsonPath("$.data.periods[7].returnPercent").value(nullValue()))
                .andExpect(jsonPath("$.data.periods[9].annualisedReturnPercent").value("6.2482"))
                .andExpect(jsonPath("$.data.benchmark.available").value(false))
                .andExpect(jsonPath("$.data.benchmark.unavailableReason").value("INDEX_DATA_NOT_LICENSED"))
                .andExpect(jsonPath("$.meta.disclaimerCode").value("PAST_PERFORMANCE"))
                .andExpect(jsonPath("$.meta.sources[*].name", contains("Test fixture")));
    }

    @Test
    void usesTheCorrectedNavOnly() throws Exception {
        store(FUND, "2026-12-23 10", "2026-12-24 99");
        jdbc.sql("UPDATE official_nav SET is_current = FALSE WHERE nav_date = '2026-12-24'").update();
        insert(FUND, "2026-12-24", 2, "10.5");

        performance(FUND).andExpect(jsonPath("$.data.periods[0].returnPercent").value("5.0000"));
    }

    @Test
    void aClosedFundEndsAtItsOwnLastNav() throws Exception {
        store(FUND, "2020-03-30 10", "2020-03-31 9");

        performance(FUND)
                .andExpect(jsonPath("$.data.endDate").value("2020-03-31"))
                .andExpect(jsonPath("$.data.periods[0].returnPercent").value("-10.0000"));
    }

    @Test
    void marksPeriodsWithALargeNavChange() throws Exception {
        store(FUND, "2026-12-16 10", "2026-12-17 1000", "2026-12-23 1010", "2026-12-24 1020");
        jdbc.sql("UPDATE official_nav SET large_change = TRUE WHERE nav_date = '2026-12-17'").update();

        performance(FUND)
                .andExpect(jsonPath("$.data.periods[1].includesLargeNavChange").value(false))
                .andExpect(jsonPath("$.data.periods[9].includesLargeNavChange").value(true));
        mvc.perform(get("/api/v1/funds/DEMO-101/performance/daily"))
                .andExpect(jsonPath("$.data[*].largeNavChange", contains(false, false, true, false)));
    }

    /** An IDCW option, a plan whose option is unknown, and a Growth option without any NAV. */
    @ParameterizedTest
    @CsvSource({"DEMO-102, PAYOUT_DATA_MISSING", "DEMO-301, OPTION_NOT_SUPPORTED", "DEMO-401, NO_NAV"})
    void saysWhyAPlanHasNoReturns(String code, String reason) throws Exception {
        if (!reason.equals("NO_NAV")) {
            store(code, "2025-12-24 10", "2026-12-23 10", "2026-12-24 11");
        }

        performance(code)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unavailableReason").value(reason))
                .andExpect(jsonPath("$.data.endDate").value(nullValue()))
                .andExpect(jsonPath("$.data.periods").isEmpty());
        mvc.perform(get("/api/v1/funds/" + code + "/performance/rolling"))
                .andExpect(jsonPath("$.data.unavailableReason").value(reason))
                .andExpect(jsonPath("$.data.medianPercent").value(nullValue()))
                .andExpect(jsonPath("$.data.returns").isEmpty());
        mvc.perform(get("/api/v1/funds/" + code + "/performance/daily"))
                .andExpect(jsonPath("$.data[*].returnPercent", reason.equals("NO_NAV")
                        ? empty() : contains(nullValue(), nullValue(), nullValue())));
    }

    /** The NAV may be shown, but nothing may be calculated from it. */
    @Test
    void calculatesNothingWithoutTheRightToDerive() throws Exception {
        store(FUND, "2025-12-24 10", "2026-12-23 10", "2026-12-24 11");
        jdbc.sql("UPDATE data_provider SET can_derive = FALSE WHERE code = 'TEST_FUNDS'").update();

        performance(FUND)
                .andExpect(jsonPath("$.data.unavailableReason").value("NOT_PERMITTED"))
                .andExpect(jsonPath("$.data.periods").isEmpty());
        mvc.perform(get("/api/v1/funds/DEMO-101/performance/rolling"))
                .andExpect(jsonPath("$.data.unavailableReason").value("NOT_PERMITTED"));
        mvc.perform(get("/api/v1/funds/DEMO-101/performance/daily"))
                .andExpect(jsonPath("$.data[0].value").value("11"))
                .andExpect(jsonPath("$.data[0].returnPercent").value(nullValue()))
                .andExpect(jsonPath("$.data[0].unavailableReason").value("NOT_PERMITTED"));
        mvc.perform(get("/api/v1/funds/DEMO-101/nav/series")).andExpect(jsonPath("$.data.length()").value(3));
    }

    @Test
    void comparesFundsUpToTheLastDayThatAllHaveReached() throws Exception {
        store(FUND, "2025-12-23 10", "2025-12-24 20", "2026-12-23 11", "2026-12-24 12");
        store(OTHER, "2025-12-22 40", "2026-12-23 50");

        compare("DEMO-401,DEMO-101,DEMO-102")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.endDate").value("2026-12-23"))
                .andExpect(jsonPath("$.data.plans[*].schemeCode", contains("DEMO-401", "DEMO-101", "DEMO-102")))
                .andExpect(jsonPath("$.data.plans[0].periods[*].period",
                        contains("1W", "1M", "3M", "6M", "1Y", "3Y", "5Y", "10Y")))
                .andExpect(jsonPath("$.data.plans[0].periods[4].returnPercent").value("25.0000"))
                .andExpect(jsonPath("$.data.plans[1].periods[4].returnPercent").value("10.0000"))
                .andExpect(jsonPath("$.data.plans[2].unavailableReason").value("PAYOUT_DATA_MISSING"))
                // The first fund's year starts one day earlier, because it has no NAV on 23 December 2025.
                .andExpect(jsonPath("$.data.warnings", contains("DIFFERENT_DATES")));
    }

    @Test
    void aFundThatStoppedPublishingDoesNotMoveTheEndDate() throws Exception {
        store(FUND, "2025-12-24 10", "2026-12-24 11");
        store(OTHER, "2024-01-01 10", "2025-01-01 11");

        compare("DEMO-101,DEMO-401")
                .andExpect(jsonPath("$.data.endDate").value("2026-12-24"))
                .andExpect(jsonPath("$.data.plans[0].periods[4].returnPercent").value("10.0000"))
                .andExpect(jsonPath("$.data.plans[1].periods[4].unavailableReason").value("NO_NAV_NEAR_END"));
    }

    @Test
    void warnsAboutDifferentCategoriesAndPlans() throws Exception {
        jdbc.sql("UPDATE scheme_plan SET option_type = 'GROWTH' WHERE scheme_code = 'DEMO-301'").update();
        store(FUND, "2025-12-24 10", "2026-12-24 11");
        store("DEMO-301", "2025-12-24 10", "2026-12-24 11");

        compare("DEMO-101,DEMO-301").andExpect(
                jsonPath("$.data.warnings", containsInAnyOrder("DIFFERENT_CATEGORIES", "DIFFERENT_PLANS")));
        compare("DEMO-101,DEMO-101")
                .andExpect(jsonPath("$.data.plans.length()").value(1))
                .andExpect(jsonPath("$.data.warnings").isEmpty());
    }

    @Test
    void hasNoEndDateWithoutAnyNav() throws Exception {
        compare("DEMO-101,DEMO-401")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.endDate").value(nullValue()))
                .andExpect(jsonPath("$.data.plans[*].unavailableReason", contains("NO_NAV", "NO_NAV")))
                .andExpect(jsonPath("$.meta.sources").isEmpty());
    }

    @Test
    void calculatesRollingReturns() throws Exception {
        store(FUND, "2025-12-22 10", "2025-12-23 10", "2026-12-22 11", "2026-12-23 9", "2026-12-24 12");

        mvc.perform(get("/api/v1/funds/DEMO-101/performance/rolling?window=1Y"))
                .andExpect(jsonPath("$.data.window").value("1Y"))
                .andExpect(jsonPath("$.data.annualised").value(false))
                .andExpect(jsonPath("$.data.count").value(3))
                .andExpect(jsonPath("$.data.minimumPercent").value("-10.0000"))
                .andExpect(jsonPath("$.data.medianPercent").value("10.0000"))
                .andExpect(jsonPath("$.data.maximumPercent").value("20.0000"))
                .andExpect(jsonPath("$.data.returns[2].startDate").value("2025-12-23"))
                .andExpect(jsonPath("$.data.returns[2].endDate").value("2026-12-24"));
        mvc.perform(get("/api/v1/funds/DEMO-101/performance/rolling?window=3Y"))
                .andExpect(jsonPath("$.data.annualised").value(true))
                .andExpect(jsonPath("$.data.unavailableReason").value("NOT_ENOUGH_HISTORY"));
    }

    /** The change on the last row of a page needs the first NAV of the next page. */
    @Test
    void listsDailyChangesAcrossPages() throws Exception {
        store(FUND, "2026-12-01 10", "2026-12-21 10", "2026-12-22 11", "2026-12-23 11", "2026-12-24 12.1");

        daily("?size=2")
                .andExpect(jsonPath("$.page.totalElements").value(5))
                .andExpect(jsonPath("$.data[*].returnPercent", contains("10.0000", "0.0000")))
                .andExpect(jsonPath("$.data[1].previousNavDate").value("2026-12-22"));
        daily("?size=2&page=1")
                .andExpect(jsonPath("$.data[0].returnPercent").value("10.0000"))
                .andExpect(jsonPath("$.data[1].unavailableReason").value("NO_NAV_NEAR_START"));
        daily("?size=2&page=2").andExpect(jsonPath("$.data[0].unavailableReason").value("NOT_ENOUGH_HISTORY"));
        daily("?from=2026-12-22&to=2026-12-23")
                .andExpect(jsonPath("$.page.totalElements").value(2))
                .andExpect(jsonPath("$.data[*].returnPercent", contains("0.0000", "10.0000")));
    }

    @Test
    void givesTheWholeSeriesForAChart() throws Exception {
        store(FUND, "2026-12-22 11.50", "2026-12-24 12", "2026-12-21 10");

        mvc.perform(get("/api/v1/funds/DEMO-101/nav/series"))
                .andExpect(jsonPath("$.data[*].navDate", contains("2026-12-21", "2026-12-22", "2026-12-24")))
                .andExpect(jsonPath("$.data[1].value").value("11.50"));
        mvc.perform(get("/api/v1/funds/DEMO-101/nav/series?from=2026-12-22&to=2026-12-23"))
                .andExpect(jsonPath("$.data[*].value", contains("11.50")));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "/DEMO-999/performance | 404", "/DEMO-502/performance | 404", "/bad_code/performance | 400",
            "/DEMO-502/performance/rolling | 404", "/DEMO-101/performance/rolling?window=2Y | 400",
            "/DEMO-502/performance/daily | 404", "/DEMO-101/performance/daily?size=101 | 400",
            "/DEMO-101/performance/daily?from=2026-12-24&to=2026-12-23 | 400",
            "/DEMO-101/nav/series?from=2026-12-24&to=2026-12-23 | 400",
            "/performance | 400", "/performance?schemeCodes= | 400", "/performance?schemeCodes=DEMO-101,x | 400",
            "/performance?schemeCodes=DEMO-101,DEMO-502 | 404"})
    void refusesUnknownOrHiddenFundsAndInvalidInput(String path, int expected) throws Exception {
        mvc.perform(get("/api/v1/funds" + path)).andExpect(status().is(expected));
    }

    @Test
    void acceptsAtMostOneHundredCodes() throws Exception {
        String codes = String.join(",", IntStream.range(0, 101).mapToObj(i -> "D" + i).toList());
        compare(codes).andExpect(status().isBadRequest());
    }

    private ResultActions performance(String code) throws Exception {
        return mvc.perform(get("/api/v1/funds/" + code + "/performance"));
    }

    private ResultActions compare(String codes) throws Exception {
        return mvc.perform(get("/api/v1/funds/performance").param("schemeCodes", codes));
    }

    private ResultActions daily(String query) throws Exception {
        return mvc.perform(get("/api/v1/funds/DEMO-101/performance/daily" + query));
    }

    /** @param navs texts such as "2026-12-24 31.40" */
    private void store(String code, String... navs) {
        for (String nav : navs) {
            insert(code, nav.split(" ")[0], 1, nav.split(" ")[1]);
        }
    }

    private void insert(String code, String date, int revision, String value) {
        jdbc.sql("""
                        INSERT INTO official_nav (scheme_plan_id, nav_date, revision, nav, source_text, is_current,
                                                  large_change, provider_code, received_at, ingestion_run_id)
                        SELECT id, :date::DATE, :revision, :nav, :text, TRUE, FALSE, 'TEST_FUNDS', now(),
                               (SELECT max(id) FROM ingestion_run)
                        FROM scheme_plan WHERE scheme_code = :code
                        """)
                .param("date", date).param("revision", revision).param("nav", new BigDecimal(value))
                .param("text", value).param("code", code).update();
    }
}
