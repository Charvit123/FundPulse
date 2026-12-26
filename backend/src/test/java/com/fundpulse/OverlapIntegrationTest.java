package com.fundpulse;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** From stored portfolios to the overlap and portfolio change APIs, with invented funds. Rolled back after each. */
@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import({TestDatabase.class, SyntheticPricesIntegrationTest.FixedTime.class})
@Transactional
@Sql({"/fixtures/fund-master.sql", "/fixtures/holdings.sql"})
class OverlapIntegrationTest {

    private static final String ALPHA = "DEMO-101";
    /** Another plan of the same fund. */
    private static final String ALPHA_IDCW = "DEMO-102";
    private static final String BETA = "DEMO-401";
    private static final String HIDDEN = "DEMO-503";
    private static final String ALPHA_FUND = "Alpha Large Cap Fund";
    private static final String CHANGES = "/api/v1/funds/DEMO-101/holdings/changes";

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    MutableClock clock;

    @BeforeEach
    void rightsAndTime() {
        clock.set("2026-12-24T15:30:00Z");
        TestPortfolios.coverBeta(jdbc);
        jdbc.sql("""
                INSERT INTO ingestion_run (job, provider_code, status, started_at, lease_until)
                VALUES ('TEST_FIXTURE', 'TEST_FUNDS', 'SUCCEEDED', now(), now())
                """).update();
    }

    @Test
    void givesSharesAndIndustriesInCommon() throws Exception {
        discloseAlpha("2026-11-30");
        discloseBeta("2026-10-31");

        overlap(ALPHA + "," + BETA)
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=60, public"))
                .andExpect(jsonPath("$.data.methodologyVersion").value("PORT-2"))
                .andExpect(jsonPath("$.data.funds[*].schemeCode", contains(ALPHA, BETA)))
                .andExpect(jsonPath("$.data.funds[*].portfolio.asOfDate", contains("2026-11-30", "2026-10-31")))
                .andExpect(jsonPath("$.data.funds[*].portfolio.overdue", contains(false, true)))
                .andExpect(jsonPath("$.data.funds[0].portfolio.largestPercent").value("50.0000"))
                .andExpect(jsonPath("$.data.funds[0].portfolio.topFivePercent").value("95.0000"))
                .andExpect(jsonPath("$.data.funds[0].portfolio.equityWithoutIsinPercent").value("5.0000"))
                // Software min(40, 30) and Bank min(50, 20)
                .andExpect(jsonPath("$.data.pairs[0].overlapPercent").value("50.0000"))
                .andExpect(jsonPath("$.data.pairs[0].firstInCommonPercent").value("90.0000"))
                .andExpect(jsonPath("$.data.pairs[0].secondInCommonPercent").value("50.0000"))
                .andExpect(jsonPath("$.data.pairs[0].commonStocks[*].sharedPercent", contains("30.0000", "20.0000")))
                // Only the industry name "Banks" is in both files.
                .andExpect(jsonPath("$.data.pairs[0].sectorOverlapPercent").value("20.0000"))
                .andExpect(jsonPath("$.data.pairs[0].commonSectors[*].name", contains("Banks")))
                .andExpect(jsonPath("$.data.sharedStocks[*].isin", contains("INE000X01014", "INE000X01022")))
                .andExpect(jsonPath("$.data.sharedStocks[0].holdings[*].weightPercent", contains("50.0000", "20.0000")))
                .andExpect(jsonPath("$.data.warnings",
                        contains("DIFFERENT_PORTFOLIO_DATES", "DIFFERENT_INDUSTRY_NAMES")))
                .andExpect(jsonPath("$.meta.demo").value(true))
                .andExpect(jsonPath("$.meta.sources[*].name", containsInAnyOrder("Test fixture",
                        "Alpha portfolios (test)", "Beta portfolios (test)")));
        // The comparison page must show the same figure.
        mvc.perform(get("/api/v1/funds/compare").param("schemeCodes", ALPHA + "," + BETA))
                .andExpect(jsonPath("$.data.overlaps[0].overlapPercent").value("50.0000"));
    }

    @Test
    void saysWhatIsMissing() throws Exception {
        discloseAlpha("2026-11-30");
        overlap(ALPHA + "," + ALPHA_IDCW + "," + BETA + ",DEMO-999," + HIDDEN)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unknownSchemeCodes", contains("DEMO-999", HIDDEN)))
                .andExpect(jsonPath("$.data.warnings", contains("SAME_FUND")))
                .andExpect(jsonPath("$.data.funds[2].portfolio.unavailableReason").value("NOT_RECEIVED"))
                .andExpect(jsonPath("$.data.funds[2].portfolio.topFivePercent").value(nullValue()))
                .andExpect(jsonPath("$.data.pairs[*].sameFund", contains(true, false, false)))
                .andExpect(jsonPath("$.data.pairs[0].overlapPercent").value("90.0000"))
                .andExpect(jsonPath("$.data.pairs[1].overlapPercent").value(nullValue()))
                .andExpect(jsonPath("$.data.pairs[1].unavailableReason").value("NO_PORTFOLIO"))
                .andExpect(jsonPath("$.data.sharedStocks[0].holdings[*].held", contains(true, true, false)));
    }

    @Test
    void calculatesNothingWithoutTheRightToDerive() throws Exception {
        discloseAlpha("2026-11-30");
        discloseAlpha("2026-10-31");
        jdbc.sql("UPDATE data_provider SET can_derive = FALSE WHERE code = 'ALPHA_PORTFOLIOS'").update();
        overlap(ALPHA + "," + ALPHA_IDCW)
                .andExpect(jsonPath("$.data.funds[0].portfolio.unavailableReason").value("NOT_PERMITTED"))
                .andExpect(jsonPath("$.data.sharedStocks", empty()));
        changes("").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unavailableReason").value("NOT_PERMITTED"))
                .andExpect(jsonPath("$.data.later").value(nullValue()))
                .andExpect(jsonPath("$.data.holdings", empty()));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "DEMO-101,bad_code | 400", "DEMO-101,DEMO-101 | 400", "DEMO-101 | 400", "A,B,C,D,E,F | 400",
            "DEMO-999,DEMO-503 | 404"})
    void refusesInvalidCodes(String codes, int expected) throws Exception {
        overlap(codes).andExpect(status().is(expected));
    }

    @Test
    void comparesTheTwoLatestPortfolios() throws Exception {
        disclose("2026-09-30", "('Old', 'INE000X01048', 'EQUITY', 'Steel', 1.00, 1)");
        disclose("2026-10-31",
                "('Demo Bank Limited', 'INE000X01014', 'EQUITY', 'Banks', 0.50, 1000)",
                "('Demo Software Limited', 'INE000X01022', 'EQUITY', 'Software', 0.30, 500)",
                "('Demo Unlisted Limited', NULL, 'EQUITY', NULL, 0.10, 10)",
                "('TREPS', NULL, 'CASH', NULL, 0.10, NULL)");
        disclose("2026-11-30",
                "('Demo Bank Limited', 'INE000X01014', 'EQUITY', 'Banks', 0.55, 1000)",
                "('Demo Twice Limited', 'INE000X01030', 'EQUITY', 'Autos', 0.42, 70)",
                "('TREPS', NULL, 'CASH', NULL, 0.03, NULL)");

        changes("")
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=60, public"))
                .andExpect(jsonPath("$.data.earlier.asOfDate").value("2026-10-31"))
                .andExpect(jsonPath("$.data.later.asOfDate").value("2026-11-30"))
                .andExpect(jsonPath("$.data.daysBetween").value(30))
                .andExpect(jsonPath("$.data.unavailableReason").value(nullValue()))
                .andExpect(jsonPath("$.data.counts[*].change", contains(
                        "NEW", "REMOVED", "INCREASED", "DECREASED", "UNCHANGED", "UNKNOWN")))
                .andExpect(jsonPath("$.data.counts[*].holdings", contains(1, 1, 1, 0, 0, 0)))
                .andExpect(jsonPath("$.data.holdings[*].name", contains(
                        "Demo Twice Limited", "Demo Software Limited", "Demo Bank Limited")))
                .andExpect(jsonPath("$.data.holdings[0].earlierWeightPercent").value(nullValue()))
                .andExpect(jsonPath("$.data.holdings[0].laterWeightPercent").value("42.0000"))
                // The weight rose with the same number of shares.
                .andExpect(jsonPath("$.data.holdings[2].differencePoints").value("5.0000"))
                .andExpect(jsonPath("$.data.holdings[2].quantityChange").value("SAME"))
                .andExpect(jsonPath("$.data.earlierUnmatched[*].name", contains("Demo Unlisted Limited")))
                .andExpect(jsonPath("$.data.laterUnmatched", empty()))
                .andExpect(jsonPath("$.data.assetClasses[*].name", contains("EQUITY", "CASH")))
                .andExpect(jsonPath("$.data.assetClasses[*].differencePoints", contains("7.0000", "-7.0000")))
                .andExpect(jsonPath("$.data.industries[*].change", contains(
                        "INCREASED", "NEW", "REMOVED", "REMOVED")))
                .andExpect(jsonPath("$.meta.sources[*].name", contains("Alpha portfolios (test)")));
        changes("?from=2026-09-30&to=2026-11-30").andExpect(jsonPath("$.data.daysBetween").value(61));
        changes("?to=2026-10-31").andExpect(jsonPath("$.data.earlier.asOfDate").value("2026-09-30"));
        changes("?to=2026-09-30")
                .andExpect(jsonPath("$.data.unavailableReason").value("NO_EARLIER_PORTFOLIO"))
                .andExpect(jsonPath("$.data.earlier").value(nullValue()))
                .andExpect(jsonPath("$.data.later.asOfDate").value("2026-09-30"));
        changes("?from=2026-11-30&to=2026-10-31").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("from"))
                .andExpect(jsonPath("$.errors[0].message").value("must be before 2026-10-31"));
        changes("?from=2026-11-30").andExpect(status().isBadRequest());
        changes("?from=2026-08-31").andExpect(status().isNotFound());
        changes("?to=31-10-2026").andExpect(status().isBadRequest());
    }

    @Test
    void usesRecordedIsinChangesFromPermittedSourcesOnly() throws Exception {
        disclose("2026-10-31", "('Demo Bank Limited', 'INE000X01014', 'EQUITY', 'Banks', 0.50, 100)");
        disclose("2026-11-30", "('Demo Bank Limited', 'INE000X01022', 'EQUITY', 'Banks', 0.50, 1000)");
        TestPortfolios.disclose(jdbc, "BETA_PORTFOLIOS", "beta Small & Mid Fund", "2026-10-31",
                "('Demo Bank Ltd', 'INE000X01014', 'EQUITY', 'Banks', 0.20)");
        changes("").andExpect(jsonPath("$.data.holdings[*].change", contains("NEW", "REMOVED")))
                .andExpect(jsonPath("$.data.holdings[0].possiblySameAsIsin").value("INE000X01014"));
        overlap(ALPHA + "," + BETA).andExpect(jsonPath("$.data.pairs[0].overlapPercent").value("0.0000"));

        jdbc.sql("""
                INSERT INTO data_provider (code, name, synthetic, can_store, can_display, can_derive)
                VALUES ('TEST_EVENTS', 'Events (test)', TRUE, TRUE, TRUE, FALSE)
                """).update();
        event("'ISIN_CHANGED', '2026-11-16', 'INE000X01022'");
        changes("").andExpect(jsonPath("$.data.holdings[*].change", contains("NEW", "REMOVED")));

        jdbc.sql("UPDATE data_provider SET can_derive = TRUE WHERE code = 'TEST_EVENTS'").update();
        changes("").andExpect(jsonPath("$.data.holdings[*].change", contains("UNCHANGED")))
                .andExpect(jsonPath("$.data.holdings[0].events[0].kind").value("ISIN_CHANGED"))
                .andExpect(jsonPath("$.data.holdings[0].events[0].effectiveOn").value("2026-11-16"))
                .andExpect(jsonPath("$.data.holdings[0].quantityChange").value(nullValue()))
                .andExpect(jsonPath("$.meta.sources[*].name", hasItem("Events (test)")));
        overlap(ALPHA + "," + BETA)
                .andExpect(jsonPath("$.data.pairs[0].overlapPercent").value("20.0000"))
                .andExpect(jsonPath("$.data.sharedStocks[0].events[0].isin").value("INE000X01014"))
                .andExpect(jsonPath("$.meta.sources[*].name", hasItem("Events (test)")));
        mvc.perform(get("/api/v1/funds/compare").param("schemeCodes", ALPHA + "," + BETA))
                .andExpect(jsonPath("$.data.overlaps[0].overlapPercent").value("20.0000"))
                .andExpect(jsonPath("$.meta.sources[*].name", hasItem("Events (test)")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"'DELISTED', '2026-11-16', 'INE000X01022'", "'MERGED', '2026-11-16', NULL",
            "'MERGED', '2026-11-16', 'INE000X01014'", "'RENAMED', '2026-11-16', 'INE000X01022'"})
    void databaseRefusesInconsistentEvents(String event) {
        jdbc.sql("""
                INSERT INTO data_provider (code, name, synthetic) VALUES ('TEST_EVENTS', 'Events (test)', TRUE)
                """).update();
        assertThatThrownBy(() -> event(event)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @ParameterizedTest
    @CsvSource({"/api/v1/funds/DEMO-999/holdings/changes, 404", "/api/v1/funds/DEMO-503/holdings/changes, 404",
            "/api/v1/funds/bad_code/holdings/changes, 400"})
    void refusesUnknownOrHiddenFunds(String path, int expected) throws Exception {
        mvc.perform(get(path)).andExpect(status().is(expected));
    }

    @Test
    void saysWhyThereIsNothingToCompare() throws Exception {
        changes("").andExpect(jsonPath("$.data.unavailableReason").value("NOT_RECEIVED"));
        jdbc.sql("DELETE FROM disclosure_source WHERE provider_code = 'ALPHA_PORTFOLIOS'").update();
        changes("").andExpect(jsonPath("$.data.unavailableReason").value("AMC_NOT_COVERED"));
    }

    private void event(String values) {
        jdbc.sql("INSERT INTO security_event (source_code, isin, kind, effective_on, successor_isin, evidence) "
                + "VALUES ('TEST_EVENTS', 'INE000X01014', " + values + ", 'Test circular')").update();
    }

    private ResultActions overlap(String codes) throws Exception {
        return mvc.perform(get("/api/v1/funds/overlap").param("schemeCodes", codes));
    }

    private ResultActions changes(String query) throws Exception {
        return mvc.perform(get(CHANGES + query));
    }

    private void discloseAlpha(String day) {
        TestPortfolios.disclose(jdbc, "ALPHA_PORTFOLIOS", ALPHA_FUND, day,
                "('Demo Bank Limited', 'INE000X01014', 'EQUITY', 'Banks', 0.50)",
                "('Demo Software Limited', 'INE000X01022', 'EQUITY', 'Software', 0.40)",
                "('Demo Unlisted Limited', NULL, 'EQUITY', NULL, 0.05)",
                "('TREPS', NULL, 'CASH', NULL, 0.05)");
    }

    private void discloseBeta(String day) {
        TestPortfolios.disclose(jdbc, "BETA_PORTFOLIOS", "beta Small & Mid Fund", day,
                "('Demo Software Ltd', 'INE000X01022', 'EQUITY', 'Computers', 0.30)",
                "('Demo Bank Ltd', 'INE000X01014', 'EQUITY', 'BANKS', 0.20)",
                "('Demo Steel Ltd', 'INE000X01048', 'EQUITY', 'Steel', 0.45)");
    }

    /** With quantities. */
    private void disclose(String day, String... lines) {
        TestPortfolios.disclose(jdbc, "ALPHA_PORTFOLIOS", ALPHA_FUND, day, lines);
    }
}
