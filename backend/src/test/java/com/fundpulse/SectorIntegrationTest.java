package com.fundpulse;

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
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** From stored portfolios to the sector APIs, with invented funds. Rolled back after each test. */
@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import({TestDatabase.class, SyntheticPricesIntegrationTest.FixedTime.class})
@Transactional
@Sql({"/fixtures/fund-master.sql", "/fixtures/holdings.sql"})
class SectorIntegrationTest {

    private static final String SECTORS = "/api/v1/funds/DEMO-101/sectors";
    private static final String COMPARED = "/api/v1/funds/sectors?schemeCodes=";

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
    void givesWeightsConcentrationAndChanges() throws Exception {
        discloseAlpha("2026-10-31", "'Banks', 0.55", "'Steel', 0.30", "NULL, 0.03");
        discloseAlpha("2026-11-30", "'Banks', 0.50", "'Software', 0.40", "NULL, 0.04");

        mvc.perform(get(SECTORS))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=60, public"))
                .andExpect(jsonPath("$.data.methodologyVersion").value("SECT-1"))
                .andExpect(jsonPath("$.data.portfolio.asOfDate").value("2026-11-30"))
                .andExpect(jsonPath("$.data.portfolio.overdue").value(false))
                .andExpect(jsonPath("$.data.portfolio.sharesPercent").value("94.0000"))
                .andExpect(jsonPath("$.data.portfolio.unnamedPercent").value("4.0000"))
                // 90 of 94 is 95.7%.
                .andExpect(jsonPath("$.data.portfolio.concentration.sectors").value(2))
                .andExpect(jsonPath("$.data.portfolio.concentration.largestName").value("Banks"))
                .andExpect(jsonPath("$.data.portfolio.concentration.topThreePercent").value("90.0000"))
                .andExpect(jsonPath("$.data.earlierAsOfDate").value("2026-10-31"))
                .andExpect(jsonPath("$.data.sectors[?(@.name == 'Banks')].differencePoints", contains("-5.0000")))
                // The other portfolio does not name it. That is not 0%, so there is no difference.
                .andExpect(jsonPath("$.data.sectors[?(@.name == 'Software')].earlierWeightPercent",
                        contains(nullValue())))
                .andExpect(jsonPath("$.data.sectors[?(@.name == 'Steel')].weightPercent", contains(nullValue())))
                .andExpect(jsonPath("$.data.sectors[?(@.name == 'Steel')].differencePoints", contains(nullValue())))
                .andExpect(jsonPath("$.meta.demo").value(true))
                .andExpect(jsonPath("$.meta.sources[*].name", contains("Alpha portfolios (test)")));
        // The page about changes between dates must show the same figure.
        mvc.perform(get("/api/v1/funds/DEMO-101/holdings/changes"))
                .andExpect(jsonPath("$.data.industries[?(@.name == 'Banks')].differencePoints", contains("-5.0000")));
    }

    @Test
    void givesNoChangeWithoutAnEarlierPortfolioAndNoConcentrationWithoutNames() throws Exception {
        discloseAlpha("2026-11-30", "'Banks', 0.50", "NULL, 0.40", "NULL, 0.05");
        mvc.perform(get(SECTORS))
                .andExpect(jsonPath("$.data.earlierAsOfDate").value(nullValue()))
                .andExpect(jsonPath("$.data.sectors[*].name", contains("Banks", null)))
                .andExpect(jsonPath("$.data.sectors[0].change").value(nullValue()))
                .andExpect(jsonPath("$.data.portfolio.concentration").value(nullValue()))
                .andExpect(jsonPath("$.data.portfolio.concentrationUnavailableReason")
                        .value("INDUSTRIES_INCOMPLETE"));
    }

    @Test
    void calculatesNothingWithoutPortfolioOrRight() throws Exception {
        mvc.perform(get(SECTORS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.portfolio.unavailableReason").value("NOT_RECEIVED"))
                .andExpect(jsonPath("$.data.sectors", empty()));

        discloseAlpha("2026-11-30", "'Banks', 0.50", "'Software', 0.40", "'Steel', 0.05");
        jdbc.sql("UPDATE data_provider SET can_derive = FALSE WHERE code = 'ALPHA_PORTFOLIOS'").update();
        mvc.perform(get(SECTORS))
                .andExpect(jsonPath("$.data.portfolio.unavailableReason").value("NOT_PERMITTED"))
                .andExpect(jsonPath("$.data.portfolio.sharesPercent").value(nullValue()))
                .andExpect(jsonPath("$.data.sectors", empty()));
    }

    @Test
    void comparesFundsByTheNamesTheyUse() throws Exception {
        discloseAlpha("2026-11-30", "'Banks', 0.50", "'Software', 0.40", "'Steel', 0.05");
        TestPortfolios.disclose(jdbc, "BETA_PORTFOLIOS", "beta Small & Mid Fund", "2026-10-31",
                "('Demo Bank', 'INE000X01014', 'EQUITY', 'BANKS', 0.20)",
                "('Demo Software', 'INE000X01022', 'EQUITY', 'IT - Software', 0.60)");

        mvc.perform(get(COMPARED + "DEMO-101,DEMO-401,DEMO-999,DEMO-503"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.funds[*].schemeCode", contains("DEMO-101", "DEMO-401")))
                .andExpect(jsonPath("$.data.unknownSchemeCodes", contains("DEMO-999", "DEMO-503")))
                .andExpect(jsonPath("$.data.funds[*].portfolio.overdue", contains(false, true)))
                .andExpect(jsonPath("$.data.sectors[*].name",
                        contains("IT - Software", "Banks", "Software", "Steel")))
                .andExpect(jsonPath("$.data.sectors[0].weightPercents", contains(null, "60.0000")))
                .andExpect(jsonPath("$.data.sectors[1].weightPercents", contains("50.0000", "20.0000")))
                .andExpect(jsonPath("$.data.sectors[*].spreadPoints", contains(null, "30.0000", null, null)))
                .andExpect(jsonPath("$.data.warnings",
                        containsInAnyOrder("DIFFERENT_PORTFOLIO_DATES", "DIFFERENT_INDUSTRY_NAMES")));
        // The overlap page must see the same weights of the sector that both name.
        mvc.perform(get("/api/v1/funds/overlap?schemeCodes=DEMO-101,DEMO-401"))
                .andExpect(jsonPath("$.data.pairs[0].sectorOverlapPercent").value("20.0000"));
        mvc.perform(get(COMPARED + "DEMO-101,DEMO-102")).andExpect(jsonPath("$.data.warnings", contains("SAME_FUND")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"DEMO-101", "", "DEMO-101,DEMO-101", "DEMO-101,bad_code", "D1,D2,D3,D4,D5,D6"})
    void refusesInvalidLists(String codes) throws Exception {
        mvc.perform(get("/api/v1/funds/sectors").param("schemeCodes", codes))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItem("schemeCodes")));
    }

    @Test
    void doesNotRevealHiddenFunds() throws Exception {
        for (String code : new String[]{"DEMO-999", "DEMO-503"}) {
            mvc.perform(get("/api/v1/funds/" + code + "/sectors")).andExpect(status().isNotFound());
        }
        mvc.perform(get(COMPARED + "DEMO-999,DEMO-503")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/funds/bad_code/sectors")).andExpect(status().isBadRequest());
    }

    /** @param shares SQL texts with the industry and weight of three shares */
    private void discloseAlpha(String day, String... shares) {
        TestPortfolios.disclose(jdbc, "ALPHA_PORTFOLIOS", "Alpha Large Cap Fund", day,
                "('Demo Bank Limited', 'INE000X01014', 'EQUITY', " + shares[0] + ")",
                "('Demo Software Limited', 'INE000X01022', 'EQUITY', " + shares[1] + ")",
                "('Demo Unlisted Limited', NULL, 'EQUITY', " + shares[2] + ")",
                "('TREPS', NULL, 'CASH', NULL, 0.05)");
    }
}
