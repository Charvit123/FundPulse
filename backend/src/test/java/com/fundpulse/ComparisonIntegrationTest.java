package com.fundpulse;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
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

/** From stored NAVs and portfolios to the comparison API, with invented funds. Rolled back after each test. */
@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import({TestDatabase.class, SyntheticPricesIntegrationTest.FixedTime.class})
@Transactional
@Sql({"/fixtures/fund-master.sql", "/fixtures/holdings.sql"})
class ComparisonIntegrationTest {

    /** Direct Growth, large cap, benchmark known. */
    private static final String ALPHA = "DEMO-101";
    /** Regular IDCW plan of the same fund. */
    private static final String ALPHA_IDCW = "DEMO-102";
    /** Direct Growth, large cap, of another fund house, without a benchmark. */
    private static final String BETA = "DEMO-401";
    /** Direct IDCW plan of a liquid fund. */
    private static final String LIQUID = "DEMO-201";
    private static final String HIDDEN = "DEMO-503";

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
                INSERT INTO data_provider (code, name, synthetic, can_store, can_display, can_derive)
                VALUES ('BETA_PORTFOLIOS', 'Beta portfolios (test)', TRUE, TRUE, TRUE, TRUE)
                """).update();
        jdbc.sql("INSERT INTO disclosure_source SELECT 'BETA_PORTFOLIOS', id, 'MONTHLY_SPREADSHEET' FROM amc "
                + "WHERE code = 'demo-beta'").update();
        jdbc.sql("""
                INSERT INTO ingestion_run (job, provider_code, status, started_at, lease_until)
                VALUES ('TEST_FIXTURE', 'TEST_FUNDS', 'SUCCEEDED', now(), now())
                """).update();
    }

    @Test
    void comparesFundsOnTheSameDates() throws Exception {
        store(ALPHA, "2023-12-22 20.00", "2025-12-23 25", "2026-12-23 27.5", "2026-12-24 28");
        store(BETA, "2025-12-23 40", "2026-12-23 50.10");
        discloseAlpha();
        disclose("BETA_PORTFOLIOS", "beta Small & Mid Fund", "2026-10-31",
                "('Demo Software Ltd', 'INE000X01022', 'EQUITY', 'Software', 0.30)",
                "('Demo Bank Ltd', 'INE000X01014', 'EQUITY', 'Banks', 0.20)",
                "('Demo Steel Ltd', 'INE000X01048', 'EQUITY', 'Steel', 0.45)");

        compare(ALPHA + "," + BETA)
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=60, public"))
                .andExpect(jsonPath("$.data.funds[*].schemeCode", contains(ALPHA, BETA)))
                .andExpect(jsonPath("$.data.funds[0].name").value("Alpha Large Cap Fund"))
                .andExpect(jsonPath("$.data.funds[0].amc.name").value("Demo Alpha Mutual Fund"))
                .andExpect(jsonPath("$.data.funds[0].category.name").value("Large Cap Fund"))
                .andExpect(jsonPath("$.data.funds[0].benchmark").value("Demo 100 TRI"))
                .andExpect(jsonPath("$.data.funds[0].plan").value("DIRECT"))
                .andExpect(jsonPath("$.data.funds[0].option").value("GROWTH"))
                .andExpect(jsonPath("$.data.funds[0].ended").value(false))
                // NAVs exactly as published, each with its own date.
                .andExpect(jsonPath("$.data.funds[*].officialNav.value", contains("28", "50.10")))
                .andExpect(jsonPath("$.data.funds[*].officialNav.navDate", contains("2026-12-24", "2026-12-23")))
                // Returns end on the last day that both have reached: 27.5 / 25 and 50.1 / 40.
                .andExpect(jsonPath("$.data.returnsEndDate").value("2026-12-23"))
                .andExpect(jsonPath("$.data.funds[*].returns.periods[4].period", contains("1Y", "1Y")))
                .andExpect(jsonPath("$.data.funds[*].returns.periods[4].returnPercent",
                        contains("10.0000", "25.2500")))
                .andExpect(jsonPath("$.data.funds[0].returns.periods[5].annualisedReturnPercent").value("11.1775"))
                .andExpect(jsonPath("$.data.funds[1].returns.periods[5].unavailableReason")
                        .value("NOT_ENOUGH_HISTORY"))
                .andExpect(jsonPath("$.data.funds[0].portfolio.asOfDate").value("2026-11-30"))
                .andExpect(jsonPath("$.data.funds[*].portfolio.overdue", contains(false, true)))
                .andExpect(jsonPath("$.data.funds[0].portfolio.holdings").value(4))
                .andExpect(jsonPath("$.data.funds[0].portfolio.securities").value(3))
                .andExpect(jsonPath("$.data.funds[0].portfolio.largestPercent").value("50.0000"))
                .andExpect(jsonPath("$.data.funds[0].portfolio.topTenPercent").value("95.0000"))
                .andExpect(jsonPath("$.data.funds[0].portfolio.equityWithoutIsinPercent").value("5.0000"))
                .andExpect(jsonPath("$.data.funds[0].portfolio.topHoldings[0].name").value("Demo Bank Limited"))
                .andExpect(jsonPath("$.data.funds[0].portfolio.industries[*].name",
                        contains("Banks", "Software", null)))
                // Software min(40, 30) and Bank min(50, 20)
                .andExpect(jsonPath("$.data.overlaps.length()").value(1))
                .andExpect(jsonPath("$.data.overlaps[0].overlapPercent").value("50.0000"))
                .andExpect(jsonPath("$.data.overlaps[0].commonStocks").value(2))
                .andExpect(jsonPath("$.data.overlaps[0].largestCommonStocks[0].isin").value("INE000X01022"))
                .andExpect(jsonPath("$.data.overlaps[0].largestCommonStocks[0].firstWeightPercent").value("40.0000"))
                .andExpect(jsonPath("$.data.warnings", containsInAnyOrder("UNKNOWN_DETAILS", "DIFFERENT_NAV_DATES",
                        "DIFFERENT_HISTORY", "DIFFERENT_PORTFOLIO_DATES", "DIFFERENT_INDUSTRY_NAMES")))
                .andExpect(jsonPath("$.meta.demo").value(true))
                .andExpect(jsonPath("$.meta.disclaimerCode").value("PAST_PERFORMANCE"))
                .andExpect(jsonPath("$.meta.sources[*].name", containsInAnyOrder("Test fixture",
                        "Alpha portfolios (test)", "Beta portfolios (test)")));
    }

    @Test
    void warnsAboutDifferentCategoriesBenchmarksPlansAndOptions() throws Exception {
        jdbc.sql("UPDATE scheme SET benchmark_id = (SELECT id FROM benchmark WHERE name = 'Hidden TRI') "
                + "WHERE name = 'beta Small & Mid Fund'").update();
        // A benchmark that may not be shown is unknown, not different.
        compare(ALPHA + "," + BETA).andExpect(jsonPath("$.data.warnings", contains("UNKNOWN_DETAILS")));

        jdbc.sql("UPDATE benchmark SET provider_code = 'TEST_FUNDS'").update();
        // Otherwise the test's own transaction would still have the old row.
        entities.clear();
        compare(ALPHA + "," + BETA).andExpect(jsonPath("$.data.warnings", contains("DIFFERENT_BENCHMARKS")));
        compare(ALPHA_IDCW + "," + LIQUID).andExpect(jsonPath("$.data.warnings",
                containsInAnyOrder("DIFFERENT_CATEGORIES", "DIFFERENT_BENCHMARKS", "DIFFERENT_PLANS")));
        compare(ALPHA + "," + ALPHA_IDCW).andExpect(jsonPath("$.data.warnings",
                containsInAnyOrder("DIFFERENT_PLANS", "DIFFERENT_OPTIONS", "SAME_FUND")));
    }

    @Test
    void warnsWhenAReturnStartsOnAnotherDay() throws Exception {
        store(ALPHA, "2025-12-24 10", "2026-12-24 11");
        store(BETA, "2025-12-22 10", "2026-12-24 12");
        compare(ALPHA + "," + BETA)
                .andExpect(jsonPath("$.data.funds[*].returns.periods[4].startDate",
                        contains("2025-12-24", "2025-12-22")))
                .andExpect(jsonPath("$.data.warnings", hasItem("DIFFERENT_RETURN_DATES")))
                .andExpect(jsonPath("$.data.warnings", not(hasItem("DIFFERENT_NAV_DATES"))));
    }

    @Test
    void saysWhatIsMissingInsteadOfShowingZero() throws Exception {
        store(ALPHA_IDCW, "2025-12-24 10", "2026-12-24 11");
        jdbc.sql("DELETE FROM disclosure_source WHERE provider_code = 'BETA_PORTFOLIOS'").update();

        compare(ALPHA_IDCW + "," + BETA)
                .andExpect(jsonPath("$.data.funds[0].returns.unavailableReason").value("PAYOUT_DATA_MISSING"))
                .andExpect(jsonPath("$.data.funds[1].returns.unavailableReason").value("NO_NAV"))
                .andExpect(jsonPath("$.data.funds[1].officialNav").value(nullValue()))
                .andExpect(jsonPath("$.data.returnsEndDate").value(nullValue()))
                .andExpect(jsonPath("$.data.funds[*].portfolio.unavailableReason",
                        contains("NOT_RECEIVED", "AMC_NOT_COVERED")))
                .andExpect(jsonPath("$.data.funds[0].portfolio.topTenPercent").value(nullValue()))
                .andExpect(jsonPath("$.data.funds[0].portfolio.topHoldings").isEmpty())
                .andExpect(jsonPath("$.data.overlaps[0].overlapPercent").value(nullValue()))
                .andExpect(jsonPath("$.data.overlaps[0].unavailableReason").value("NO_PORTFOLIO"));
    }

    /** The portfolio may be shown on the fund page, but nothing may be calculated from it. */
    @Test
    void calculatesNothingWithoutTheRightToDerive() throws Exception {
        store(ALPHA, "2025-12-24 10", "2026-12-24 11");
        discloseAlpha();
        jdbc.sql("UPDATE data_provider SET can_derive = FALSE").update();

        compare(ALPHA + "," + ALPHA_IDCW)
                .andExpect(jsonPath("$.data.funds[0].officialNav.value").value("11"))
                .andExpect(jsonPath("$.data.funds[0].returns.unavailableReason").value("NOT_PERMITTED"))
                .andExpect(jsonPath("$.data.funds[0].portfolio.unavailableReason").value("NOT_PERMITTED"))
                .andExpect(jsonPath("$.data.funds[0].portfolio.topHoldings").isEmpty());
        growth(ALPHA + "," + ALPHA_IDCW, "MAX").andExpect(jsonPath("$.data.plans[*].unavailableReason",
                contains("NOT_PERMITTED", "PAYOUT_DATA_MISSING")));
    }

    @Test
    void givesOverlapForEveryPairAndMarksPlansOfOneFund() throws Exception {
        discloseAlpha();
        disclose("ALPHA_PORTFOLIOS", "Alpha Liquid Fund", "2026-11-30",
                "('Demo Bill', 'INE000X01022', 'MONEY_MARKET', NULL, 1.00)");

        compare(ALPHA + "," + ALPHA_IDCW + "," + LIQUID)
                .andExpect(jsonPath("$.data.overlaps[*].firstSchemeCode", contains(ALPHA, ALPHA, ALPHA_IDCW)))
                .andExpect(jsonPath("$.data.overlaps[*].secondSchemeCode", contains(ALPHA_IDCW, LIQUID, LIQUID)))
                .andExpect(jsonPath("$.data.overlaps[*].sameFund", contains(true, false, false)))
                // Shares with an ISIN are 90% of the fund.
                .andExpect(jsonPath("$.data.overlaps[0].overlapPercent").value("90.0000"))
                .andExpect(jsonPath("$.data.overlaps[1].unavailableReason").value("NO_SHARES"));
    }

    @Test
    void reportsUnknownAndHiddenCodesAndComparesTheRest() throws Exception {
        compare(ALPHA + ",DEMO-999," + BETA + "," + HIDDEN)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.funds[*].schemeCode", contains(ALPHA, BETA)))
                .andExpect(jsonPath("$.data.unknownSchemeCodes", contains("DEMO-999", HIDDEN)));
        compare("DEMO-999," + HIDDEN)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.detail", containsString("DEMO-999")));
        growth("DEMO-999," + HIDDEN, "1Y").andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "DEMO-101,bad_code | must be a scheme code",
            "DEMO-101,DEMO-401,DEMO-101 | must not have DEMO-101 more than once",
            "DEMO-101 | must have 2 to 5 scheme codes",
            "'' | must have 2 to 5 scheme codes",
            "D1,D2,D3,D4,D5,D6 | must have 2 to 5 scheme codes"})
    void refusesInvalidDuplicateTooFewAndTooManyCodes(String codes, String message) throws Exception {
        for (ResultActions answer : new ResultActions[]{compare(codes), growth(codes, "1Y")}) {
            answer.andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.errors[*].field", hasItem("schemeCodes")))
                    .andExpect(jsonPath("$.errors[*].message", hasItem(message)));
        }
        mvc.perform(get("/api/v1/funds/compare")).andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "AUM | cannot have AUM: NO_APPROVED_SOURCE",
            "RETURNS,EXPENSE_RATIO | cannot have EXPENSE_RATIO: NO_APPROVED_SOURCE",
            "BENCHMARK_RETURNS | cannot have BENCHMARK_RETURNS: INDEX_DATA_NOT_LICENSED",
            "RISK_METRICS | cannot have RISK_METRICS: NOT_BUILT",
            "STARS | must be among OFFICIAL_NAV, RETURNS, PORTFOLIO, OVERLAP"})
    void refusesUnsupportedFieldsWithTheReason(String fields, String message) throws Exception {
        mvc.perform(get("/api/v1/funds/compare").param("schemeCodes", "DEMO-101,DEMO-401").param("fields", fields))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("fields"))
                .andExpect(jsonPath("$.errors[0].message").value(message));
    }

    @Test
    void givesOnlyTheRequestedFieldsAndListsTheUnsupportedOnes() throws Exception {
        store(ALPHA, "2026-12-24 11");
        discloseAlpha();
        mvc.perform(get("/api/v1/funds/compare?schemeCodes=DEMO-101,DEMO-102&fields=OVERLAP"))
                .andExpect(jsonPath("$.data.fields", contains("OVERLAP")))
                .andExpect(jsonPath("$.data.overlaps[0].overlapPercent").value("90.0000"))
                .andExpect(jsonPath("$.data.funds[0].officialNav").value(nullValue()))
                .andExpect(jsonPath("$.data.funds[0].returns").value(nullValue()))
                .andExpect(jsonPath("$.data.funds[0].portfolio").value(nullValue()));
        mvc.perform(get("/api/v1/funds/compare?schemeCodes=DEMO-101,DEMO-102&fields=OFFICIAL_NAV"))
                .andExpect(jsonPath("$.data.funds[0].officialNav.value").value("11"))
                .andExpect(jsonPath("$.data.overlaps", empty()))
                .andExpect(jsonPath("$.data.unsupportedFields[*].field",
                        hasItems("AUM", "EXPENSE_RATIO", "BENCHMARK_RETURNS", "RISK_METRICS")));
    }

    @Test
    void drawsGrowthFromTheFirstDayThatAllFundsHave() throws Exception {
        store(ALPHA, "2024-01-01 10", "2025-06-30 20", "2025-07-02 22", "2026-12-24 30");
        store(BETA, "2025-07-01 50", "2026-12-24 40", "2026-12-25 41");

        growth(ALPHA + "," + BETA, "MAX")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.startDate").value("2025-07-01"))
                .andExpect(jsonPath("$.data.endDate").value("2026-12-24"))
                .andExpect(jsonPath("$.data.plans[0].points[*].navDate",
                        contains("2025-06-30", "2025-07-02", "2026-12-24")))
                .andExpect(jsonPath("$.data.plans[0].points[*].value", contains("100.0000", "110.0000", "150.0000")))
                .andExpect(jsonPath("$.data.plans[1].points[*].value", contains("100.0000", "80.0000")));
        growth(ALPHA + "," + BETA, "3Y")
                .andExpect(jsonPath("$.data.startDate").value("2023-12-24"))
                .andExpect(jsonPath("$.data.plans[*].unavailableReason",
                        contains("NOT_ENOUGH_HISTORY", "NOT_ENOUGH_HISTORY")));
        growth(ALPHA + "," + BETA, "2Y").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("period"));
    }

    @Test
    void neitherAClosedNorANewFundShortensTheOthers() throws Exception {
        store(ALPHA, "2024-01-01 10", "2026-12-24 30");
        store(BETA, "2020-01-01 50", "2021-01-01 40");
        growth(ALPHA + "," + BETA, "MAX")
                .andExpect(jsonPath("$.data.startDate").value("2024-01-01"))
                .andExpect(jsonPath("$.data.plans[0].points.length()").value(2))
                .andExpect(jsonPath("$.data.plans[1].unavailableReason").value("NO_NAV_NEAR_END"));

        jdbc.sql("DELETE FROM official_nav WHERE scheme_plan_id = "
                + "(SELECT id FROM scheme_plan WHERE scheme_code = 'DEMO-401')").update();
        store(BETA, "2026-12-24 10");
        growth(ALPHA + "," + BETA, "MAX")
                .andExpect(jsonPath("$.data.startDate").value("2024-01-01"))
                .andExpect(jsonPath("$.data.plans[1].unavailableReason").value("NOT_ENOUGH_HISTORY"));
    }

    private ResultActions compare(String codes) throws Exception {
        return mvc.perform(get("/api/v1/funds/compare").param("schemeCodes", codes));
    }

    private ResultActions growth(String codes, String period) throws Exception {
        return mvc.perform(
                get("/api/v1/funds/compare/growth").param("schemeCodes", codes).param("period", period));
    }

    /** @param navs texts such as "2026-12-24 31.40" */
    private void store(String code, String... navs) {
        for (String nav : navs) {
            String value = nav.split(" ")[1];
            jdbc.sql("""
                            INSERT INTO official_nav (scheme_plan_id, nav_date, revision, nav, source_text, is_current,
                                                      large_change, provider_code, received_at, ingestion_run_id)
                            SELECT id, :date::DATE, 1, :nav, :text, TRUE, FALSE, 'TEST_FUNDS', now(),
                                   (SELECT max(id) FROM ingestion_run)
                            FROM scheme_plan WHERE scheme_code = :code
                            """)
                    .param("date", nav.split(" ")[0]).param("nav", new BigDecimal(value)).param("text", value)
                    .param("code", code).update();
        }
    }

    private void discloseAlpha() {
        disclose("ALPHA_PORTFOLIOS", "Alpha Large Cap Fund", "2026-11-30",
                "('Demo Bank Limited', 'INE000X01014', 'EQUITY', 'Banks', 0.50)",
                "('Demo Software Limited', 'INE000X01022', 'EQUITY', 'Software', 0.40)",
                "('Demo Unlisted Limited', NULL, 'EQUITY', NULL, 0.05)",
                "('TREPS', NULL, 'CASH', NULL, 0.05)");
    }

    /** @param lines SQL rows with name, ISIN, kind of asset, industry and weight */
    private void disclose(String provider, String scheme, String day, String... lines) {
        String key = scheme + day;
        jdbc.sql("""
                        INSERT INTO disclosure_file (provider_code, sha256, file_name, content, received_at,
                                                     ingestion_run_id)
                        SELECT :provider, :key, 'test.xlsx', '', now(), max(id) FROM ingestion_run
                        """).param("provider", provider).param("key", key).update();
        jdbc.sql("""
                        INSERT INTO portfolio_disclosure (scheme_id, as_of_date, revision, is_current, provider_code,
                                                          file_id, sheet_name, holding_count, fingerprint, received_at,
                                                          ingestion_run_id)
                        SELECT s.id, :day::DATE, 1, TRUE, :provider, f.id, 'test', :count, :key, now(),
                               f.ingestion_run_id
                        FROM scheme s, disclosure_file f WHERE s.name = :scheme AND f.sha256 = :key
                        """)
                .param("day", day).param("provider", provider).param("count", lines.length).param("key", key)
                .param("scheme", scheme).update();
        jdbc.sql("""
                        INSERT INTO portfolio_holding (disclosure_id, position, source_row, name, isin, asset_class,
                                                       industry, weight, source_text)
                        SELECT d.id, row_number() OVER (), 1, v.name, v.isin, v.type, v.industry, v.weight, 'test'
                        FROM portfolio_disclosure d, (VALUES %s) AS v (name, isin, type, industry, weight)
                        WHERE d.fingerprint = :key
                        """.formatted(String.join(", ", lines))).param("key", key).update();
    }
}
