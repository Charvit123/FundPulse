package com.fundpulse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fundpulse.inav.domain.EstimateJob;
import com.fundpulse.inav.domain.EstimateJob.Result;
import java.math.BigDecimal;
import java.util.List;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * From stored data to the overview, with invented funds. Both funds of the category hold the same bank and software
 * company. 24 December 2026 is a Thursday, and 25 December a holiday. Rolled back after each test.
 */
@SpringBootTest(properties = "fundpulse.market-data.provider=SYNTHETIC")
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import({TestDatabase.class, SyntheticPricesIntegrationTest.FixedTime.class})
@Transactional
@Sql({"/fixtures/fund-master.sql", "/fixtures/holdings.sql", "/fixtures/indicative-nav.sql"})
class MarketOverviewIntegrationTest {

    private static final String OVERVIEW = "/api/v1/market/overview";
    private static final String MOVERS = "/api/v1/market/movers";

    @Autowired
    EstimateJob job;
    @Autowired
    MutableClock clock;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    MockMvc mvc;

    /**
     * Alpha has 50% bank, 40% software and 5% without a price. Beta has 10% bank and 85% software. Both have 5% cash.
     * At 10:40 the bank is 1% up. At 10:45 it is 1% up, and the software company 0.5% down.
     */
    @BeforeEach
    void data() {
        secondPortfolio();
        clock.set("2026-12-24T05:26:00Z");
        prices("2026-12-24T05:10:00Z", "101", "200");
        assertThat(job.run()).isEqualTo(Result.SUCCEEDED);
        clock.set("2026-12-24T05:31:00Z");
        prices("2026-12-24T05:15:00Z", "101", "199");
        assertThat(job.run()).isEqualTo(Result.SUCCEEDED);
    }

    @Test
    void showsTheEstimatesOfAllFundsAtOneMoment() throws Exception {
        // Alpha: (0.5 - 0.2) / 0.947368 = 0.316667%. Beta: 0.1 - 0.425 = -0.325%.
        overview()
                .andExpect(header().string("Cache-Control", "max-age=30, public"))
                .andExpect(jsonPath("$.data.estimates.demo").value(true))
                .andExpect(jsonPath("$.data.estimates.methodologyVersion").value("EQ-1"))
                .andExpect(jsonPath("$.data.estimates.unavailableReason").value(nullValue()))
                .andExpect(jsonPath("$.data.estimates.basis.tradeDate").value("2026-12-24"))
                .andExpect(jsonPath("$.data.estimates.basis.valuationAt").value("2026-12-24T05:15:00Z"))
                .andExpect(jsonPath("$.data.estimates.basis.calculatedAt").value("2026-12-24T05:31:00Z"))
                .andExpect(jsonPath("$.data.estimates.basis.freshness").value("DELAYED"))
                .andExpect(jsonPath("$.data.estimates.basis.priceDelayMinutes").value(15))
                .andExpect(jsonPath("$.data.estimates.basis.lowestCoveragePercent").value("94.7368"))
                .andExpect(jsonPath("$.data.estimates.basis.oldestPortfolioDate").value("2026-11-30"))
                .andExpect(jsonPath("$.data.estimates.funds.total").value(2))
                .andExpect(jsonPath("$.data.estimates.funds.up").value(1))
                .andExpect(jsonPath("$.data.estimates.funds.down").value(1))
                .andExpect(jsonPath("$.data.estimates.funds.withoutEstimate").value(0))
                .andExpect(jsonPath("$.data.estimates.direction").value("MIXED"))
                // (0.316667 - 0.325) / 2
                .andExpect(jsonPath("$.data.estimates.medianChangePercent").value("-0.0042"))
                .andExpect(jsonPath("$.data.estimates.rises[*].schemeCode", contains("DEMO-101")))
                .andExpect(jsonPath("$.data.estimates.rises[0].changePercent").value("0.3167"))
                .andExpect(jsonPath("$.data.estimates.rises[0].coveragePercent").value("94.7368"))
                .andExpect(jsonPath("$.data.estimates.rises[0].complete").value(false))
                .andExpect(jsonPath("$.data.estimates.rises[0].portfolioDate").value("2026-11-30"))
                .andExpect(jsonPath("$.data.estimates.falls[*].schemeCode", contains("DEMO-401")))
                .andExpect(jsonPath("$.data.estimates.falls[0].changePercent").value("-0.3250"))
                .andExpect(jsonPath("$.meta.demo").value(true))
                .andExpect(jsonPath("$.meta.disclaimerCode").value("INAV_STANDARD"));
    }

    /** At 10:40: 0.5 / 0.947368 = 0.527778% and 0.1%. */
    @Test
    void showsHowTheDayWent() throws Exception {
        overview()
                .andExpect(jsonPath("$.data.estimates.day[*].valuationAt",
                        contains("2026-12-24T05:10:00Z", "2026-12-24T05:15:00Z")))
                .andExpect(jsonPath("$.data.estimates.day[*].medianChangePercent", contains("0.3139", "-0.0042")))
                .andExpect(jsonPath("$.data.estimates.day[*].funds", contains(2, 2)))
                .andExpect(jsonPath("$.data.estimates.rises[0].dayChangePercents", contains("0.5278", "0.3167")))
                .andExpect(jsonPath("$.data.estimates.falls[0].dayChangePercents", contains("0.1000", "-0.3250")));
    }

    /** Banks add 0.5 and 0.1 points with 50% and 10%, and software -0.2 and -0.425 with 40% and 85%. */
    @Test
    void addsUpTheSectorsOfAllFunds() throws Exception {
        industries("DEMO-101", "Software");
        overview()
                .andExpect(jsonPath("$.data.estimates.sectors.funds").value(2))
                .andExpect(jsonPath("$.data.estimates.sectors.sectors[*].name", contains("Software", "Banks")))
                // (45 + 85) / 2 and (50 + 10) / 2
                .andExpect(jsonPath("$.data.estimates.sectors.sectors[*].averageWeightPercent",
                        contains("65.0000", "30.0000")))
                .andExpect(jsonPath("$.data.estimates.sectors.sectors[*].changePercent",
                        contains("-0.5000", "1.0000")))
                .andExpect(jsonPath("$.data.estimates.sectors.sectors[*].funds", contains(2, 2)));

        industries("DEMO-101", null);
        overview()
                .andExpect(jsonPath("$.data.estimates.sectors.funds").value(1))
                .andExpect(jsonPath("$.data.estimates.sectors.fundsWithoutSectors").value(1));
    }

    /** A run in progress has replaced one of the funds. The overview stays at the last complete moment. */
    @Test
    void waitsForARunToFinish() throws Exception {
        clock.set("2026-12-24T05:36:00Z");
        prices("2026-12-24T05:20:00Z", "110", "220");
        assertThat(job.run()).isEqualTo(Result.SUCCEEDED);
        jdbc.sql("UPDATE estimate_run SET status = 'RUNNING' WHERE valuation_time = '2026-12-24T05:20Z'").update();
        overview()
                .andExpect(jsonPath("$.data.estimates.basis.valuationAt").value("2026-12-24T05:15:00Z"))
                .andExpect(jsonPath("$.data.estimates.day.length()").value(2))
                .andExpect(jsonPath("$.data.estimates.rises[0].dayChangePercents.length()").value(2));
    }

    @Test
    void saysHowManyFundsHaveNoEstimateAndWhy() throws Exception {
        jdbc.sql("""
                UPDATE portfolio_estimate SET status = 'WITHHELD', withheld_reason = 'LOW_COVERAGE', movement = NULL
                WHERE scheme_id = (SELECT scheme_id FROM scheme_plan WHERE scheme_code = 'DEMO-401')
                """).update();
        overview()
                .andExpect(jsonPath("$.data.estimates.funds.withoutEstimate").value(1))
                .andExpect(jsonPath("$.data.estimates.withoutEstimate[0].reason").value("LOW_COVERAGE"))
                .andExpect(jsonPath("$.data.estimates.withoutEstimate[0].funds").value(1))
                .andExpect(jsonPath("$.data.estimates.direction").value("MOSTLY_UP"))
                .andExpect(jsonPath("$.data.estimates.falls", empty()))
                .andExpect(jsonPath("$.data.notices[?(@.kind == 'FUNDS_WITHOUT_ESTIMATE')].funds", contains(1)));

        jdbc.sql("""
                UPDATE portfolio_estimate SET status = 'WITHHELD', withheld_reason = 'LOW_COVERAGE', movement = NULL
                """).update();
        overview()
                .andExpect(jsonPath("$.data.estimates.unavailableReason").value(nullValue()))
                .andExpect(jsonPath("$.data.estimates.medianChangePercent").value(nullValue()))
                .andExpect(jsonPath("$.data.estimates.basis.lowestCoveragePercent").value(nullValue()))
                .andExpect(jsonPath("$.data.estimates.direction").value(nullValue()))
                .andExpect(jsonPath("$.data.estimates.day", empty()));
    }

    @Test
    void hidesEstimatesWithoutRightsReleaseOrApproval() throws Exception {
        for (String right : List.of("can_display", "can_derive")) {
            jdbc.sql("UPDATE data_provider SET " + right + " = FALSE WHERE code = 'ALPHA_PORTFOLIOS'").update();
            expectNoEstimates("NOT_PERMITTED");
            jdbc.sql("UPDATE data_provider SET " + right + " = TRUE WHERE code = 'ALPHA_PORTFOLIOS'").update();
        }
        jdbc.sql("""
                UPDATE data_provider SET synthetic = FALSE, evidence_url = 'test', reviewed_by = 'test',
                       reviewed_on = '2026-12-24' WHERE code IN ('SYNTHETIC', 'ALPHA_PORTFOLIOS')
                """).update();
        expectNoEstimates("NOT_RELEASED")
                .andExpect(jsonPath("$.data.notices[*].kind").value(
                        org.hamcrest.Matchers.hasItem("ESTIMATES_NOT_RELEASED")));
    }

    @Test
    void saysWhyThereAreNoEstimatesYet() throws Exception {
        jdbc.sql("UPDATE estimate_run SET status = 'FAILED'").update();
        expectNoEstimates("NOT_CALCULATED");
        jdbc.sql("DELETE FROM estimate_category").update();
        expectNoEstimates("NO_SUPPORTED_FUNDS").andExpect(jsonPath("$.data.estimates.funds.total").value(0));
    }

    /** Over the holiday and the weekend the last session stays, with its date. On Monday it becomes stale. */
    @Test
    void saysWhereTheMarketIsAndHowOldTheEstimatesAre() throws Exception {
        overview()
                .andExpect(jsonPath("$.data.session.state").value("OPEN"))
                .andExpect(jsonPath("$.data.session.opensAt").value("2026-12-24T03:45:00Z"))
                .andExpect(jsonPath("$.data.session.closesAt").value("2026-12-24T10:00:00Z"))
                .andExpect(jsonPath("$.data.session.next.date").value("2026-12-28"));
        clock.set("2026-12-25T05:30:00Z");
        overview()
                .andExpect(jsonPath("$.data.session.state").value("HOLIDAY"))
                .andExpect(jsonPath("$.data.session.holiday").value("Christmas"))
                .andExpect(jsonPath("$.data.session.opensAt").value(nullValue()))
                .andExpect(jsonPath("$.data.estimates.basis.tradeDate").value("2026-12-24"))
                .andExpect(jsonPath("$.data.estimates.basis.freshness").value("STALE"))
                .andExpect(jsonPath("$.data.freshness.prices.status").value("STALE"))
                .andExpect(jsonPath("$.data.notices[0].kind").value("PRICES_STALE"))
                .andExpect(jsonPath("$.data.notices[1].kind").value("ESTIMATES_STALE"));
        clock.set("2026-12-26T05:30:00Z");
        overview().andExpect(jsonPath("$.data.session.state").value("WEEKEND"));
        clock.set("2027-12-31T05:30:00Z");
        overview().andExpect(jsonPath("$.data.session.next").value(nullValue()));
        clock.set("2028-01-03T05:30:00Z");
        overview().andExpect(jsonPath("$.data.notices[*].kind").value(
                org.hamcrest.Matchers.hasItem("HOLIDAYS_UNKNOWN")));
    }

    /** One year: 110 / 100 and 130 / 100, so the median is 20%. Only Direct Growth plans count. */
    @Test
    void showsOfficialReturnsOfEachCategoryApartFromTheEstimates() throws Exception {
        nav("DEMO-101", "2025-12-23", "100");
        nav("DEMO-101", "2026-12-23", "110");
        nav("DEMO-401", "2025-12-23", "100");
        nav("DEMO-401", "2026-12-23", "130");
        nav("DEMO-201", "2026-12-23", "1000");
        overview()
                .andExpect(jsonPath("$.data.categories.methodologyVersion").value("PERF-1"))
                .andExpect(jsonPath("$.data.categories.disclaimerCode").value("PAST_PERFORMANCE"))
                .andExpect(jsonPath("$.data.categories.unavailableReason").value(nullValue()))
                .andExpect(jsonPath("$.data.categories.endDate").value("2026-12-23"))
                .andExpect(jsonPath("$.data.categories.categories[*].code", contains("equity-large-cap")))
                .andExpect(jsonPath("$.data.categories.categories[0].funds").value(2))
                .andExpect(jsonPath("$.data.categories.categories[0].periods[?(@.period == '1Y')].medianReturnPercent",
                        contains("20.0000")))
                .andExpect(jsonPath("$.data.categories.categories[0].periods[?(@.period == '1Y')].funds", contains(2)))
                .andExpect(jsonPath("$.data.categories.categories[0].periods[?(@.period == '3Y')].funds", contains(0)))
                // Of all three funds. The merged one does not count.
                .andExpect(jsonPath("$.data.freshness.officialNavs.newest").value("2026-12-23"))
                .andExpect(jsonPath("$.data.freshness.officialNavs.expected").value("2026-12-23"))
                .andExpect(jsonPath("$.data.freshness.officialNavs.upToDate").value(3))
                .andExpect(jsonPath("$.data.freshness.officialNavs.missing").value(0));

        clock.set("2026-12-28T06:00:00Z");
        overview().andExpect(jsonPath("$.data.notices[?(@.kind == 'NAVS_LATE')].funds", contains(3)));
    }

    @Test
    void saysWhyThereAreNoReturns() throws Exception {
        overview().andExpect(jsonPath("$.data.categories.unavailableReason").value("NO_NAV"))
                .andExpect(jsonPath("$.data.categories.categories", empty()));
        nav("DEMO-101", "2026-12-23", "110");
        jdbc.sql("UPDATE data_provider SET can_derive = FALSE WHERE code = 'TEST_FUNDS'").update();
        overview().andExpect(jsonPath("$.data.categories.unavailableReason").value("NOT_PERMITTED"));
    }

    @Test
    void showsIndexLevelsOnlyFromASourceWithRights() throws Exception {
        overview().andExpect(jsonPath("$.data.indices.unavailableReason").value("INDEX_DATA_NOT_LICENSED"))
                .andExpect(jsonPath("$.data.indices.indices", empty()));
        jdbc.sql("""
                INSERT INTO benchmark_total_return_level (benchmark_id, level_date, level, provider_code)
                SELECT id, day::DATE, level, 'TEST_FUNDS' FROM benchmark,
                       (VALUES ('2026-12-22', 20000), ('2026-12-23', 20100)) AS v (day, level)
                """).update();
        // The other benchmark is from a source that may not be shown.
        overview().andExpect(jsonPath("$.data.indices.unavailableReason").value(nullValue()))
                .andExpect(jsonPath("$.data.indices.indices[*].name", contains("Demo 100 TRI")))
                .andExpect(jsonPath("$.data.indices.indices[0].date").value("2026-12-23"))
                .andExpect(jsonPath("$.data.indices.indices[0].changePercent").value("0.5000"));
        jdbc.sql("UPDATE data_provider SET can_derive = FALSE WHERE code = 'TEST_FUNDS'").update();
        overview().andExpect(jsonPath("$.data.indices.unavailableReason").value("INDEX_DATA_NOT_LICENSED"));
    }

    @Test
    void saysHowOldThePortfoliosAre() throws Exception {
        jdbc.sql("UPDATE portfolio_disclosure SET as_of_date = '2026-10-31' WHERE fingerprint = 'test'").update();
        overview()
                .andExpect(jsonPath("$.data.freshness.portfolios.newest").value("2026-11-30"))
                .andExpect(jsonPath("$.data.freshness.portfolios.oldest").value("2026-10-31"))
                .andExpect(jsonPath("$.data.freshness.portfolios.disclosed").value(2))
                .andExpect(jsonPath("$.data.freshness.portfolios.overdue").value(1))
                .andExpect(jsonPath("$.data.freshness.portfolios.missing").value(1));
    }

    @Test
    void listsTheMoversOfOneCategory() throws Exception {
        mvc.perform(get(MOVERS).param("category", "equity-large-cap").param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=30, public"))
                .andExpect(jsonPath("$.data.category").value("equity-large-cap"))
                .andExpect(jsonPath("$.data.funds").value(2))
                .andExpect(jsonPath("$.data.day.length()").value(2))
                .andExpect(jsonPath("$.data.rises[*].schemeCode", contains("DEMO-101")))
                .andExpect(jsonPath("$.data.falls[*].schemeCode", contains("DEMO-401")))
                .andExpect(jsonPath("$.meta.disclaimerCode").value("INAV_STANDARD"));
        mvc.perform(get(MOVERS).param("category", "debt-liquid"))
                .andExpect(jsonPath("$.data.funds").value(0))
                .andExpect(jsonPath("$.data.rises", empty()));
    }

    @Test
    void validatesInputAndIsReadOnly() throws Exception {
        mvc.perform(get(MOVERS).param("category", "Large Cap")).andExpect(status().isBadRequest());
        for (String limit : List.of("0", "51", "all")) {
            mvc.perform(get(MOVERS).param("limit", limit)).andExpect(status().isBadRequest());
        }
        mvc.perform(post(OVERVIEW)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/market/unknown")).andExpect(status().isNotFound());
    }

    private ResultActions overview() throws Exception {
        return mvc.perform(get(OVERVIEW)).andExpect(status().isOk());
    }

    private ResultActions expectNoEstimates(String reason) throws Exception {
        return overview()
                .andExpect(jsonPath("$.data.estimates.unavailableReason").value(reason))
                .andExpect(jsonPath("$.data.estimates.basis").value(nullValue()))
                .andExpect(jsonPath("$.data.estimates.medianChangePercent").value(nullValue()))
                .andExpect(jsonPath("$.data.estimates.day", empty()))
                .andExpect(jsonPath("$.data.estimates.rises", empty()))
                .andExpect(jsonPath("$.data.estimates.sectors.sectors", empty()));
    }

    private void secondPortfolio() {
        jdbc.sql("""
                INSERT INTO portfolio_disclosure (scheme_id, as_of_date, revision, is_current, provider_code, file_id,
                       sheet_name, holding_count, fingerprint, received_at, ingestion_run_id)
                SELECT s.id, '2026-11-30', 1, TRUE, d.provider_code, d.file_id, 'second', 3, 'second', now(),
                       d.ingestion_run_id
                FROM scheme s, portfolio_disclosure d
                WHERE s.name = 'beta Small & Mid Fund' AND d.fingerprint = 'test'
                """).update();
        jdbc.sql("""
                INSERT INTO portfolio_holding (disclosure_id, position, source_row, name, isin, asset_class, industry,
                                               weight, source_text)
                SELECT d.id, v.position, v.position, v.name, v.isin, v.type, v.industry, v.weight, 'test'
                FROM portfolio_disclosure d, (VALUES
                    (1, 'Demo Software Limited', 'INE000X01022', 'EQUITY', 'Software', 0.85),
                    (2, 'Demo Bank Limited', 'INE000X01014', 'EQUITY', 'Banks', 0.10),
                    (3, 'TREPS', NULL, 'CASH', NULL, 0.05)
                ) AS v (position, name, isin, type, industry, weight)
                WHERE d.fingerprint = 'second'
                """).update();
    }

    /** Names the sectors of a fund's stored estimates. The 50% are the bank. */
    private void industries(String schemeCode, String others) {
        jdbc.sql("""
                        UPDATE estimate_holding h
                        SET industry = CASE WHEN h.weight = 0.5 THEN 'Banks' ELSE :others::TEXT END
                        FROM portfolio_estimate e JOIN scheme_plan p ON p.scheme_id = e.scheme_id
                        WHERE h.estimate_id = e.id AND p.scheme_code = :code
                        """)
                .param("others", others, java.sql.Types.VARCHAR).param("code", schemeCode).update();
    }

    private void prices(String at, String bank, String software) {
        price("T1", at, "100", bank);
        price("T4", at, "200", software);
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

    private void nav(String schemeCode, String day, String value) {
        jdbc.sql("""
                        INSERT INTO official_nav (scheme_plan_id, nav_date, revision, nav, source_text, is_current,
                                                  large_change, provider_code, received_at, ingestion_run_id)
                        SELECT id, :day::DATE, 1, :nav::NUMERIC, :nav, TRUE, FALSE, 'TEST_FUNDS', now(),
                               (SELECT max(id) FROM ingestion_run)
                        FROM scheme_plan WHERE scheme_code = :code
                        """)
                .param("day", day).param("nav", value).param("code", schemeCode).update();
    }
}
