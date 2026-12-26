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
import java.sql.Types;
import java.time.LocalDate;
import java.util.List;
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

/**
 * From stored prices, holdings and NAVs to the API, with invented funds. 24 December 2026 is a Thursday, and the trading
 * day before it is the 23rd. Prices are delayed by 15 minutes. Rolled back after each test.
 */
@SpringBootTest(properties = "fundpulse.market-data.provider=SYNTHETIC")
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import({TestDatabase.class, SyntheticPricesIntegrationTest.FixedTime.class})
@Transactional
@Sql({"/fixtures/fund-master.sql", "/fixtures/holdings.sql", "/fixtures/indicative-nav.sql"})
class IndicativeNavIntegrationTest {

    /** Direct Growth. */
    private static final String FUND = "/api/v1/funds/DEMO-101/indicative-nav";
    private static final String CONTRIBUTIONS = FUND + "/contributions";
    /** Same fund and portfolio, but an IDCW option. */
    private static final String IDCW = "/api/v1/funds/DEMO-102/indicative-nav";
    private static final String TEN_FORTY_FIVE = "2026-12-24T05:15:00Z";

    @Autowired
    EstimateJob job;
    @Autowired
    MutableClock clock;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    MockMvc mvc;

    @BeforeEach
    void pricesAndNav() {
        clock.set("2026-12-24T05:31:00Z");
        price("T1", TEN_FORTY_FIVE, "100", "101");
        price("T4", TEN_FORTY_FIVE, "200", "199");
        nav("DEMO-101", "2026-12-23", "50.1234");
        nav("DEMO-102", "2026-12-23", "20.0000");
    }

    /** Priced 50% x 1% - 40% x 0.5% = 0.30%, applied to 95% instead of 90%: 0.316667%. */
    @Test
    void showsTheEstimateBesideItsOfficialBaseWithEverythingItDependsOn() throws Exception {
        assertThat(job.run()).isEqualTo(Result.SUCCEEDED);

        mvc.perform(get(FUND))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=30, public"))
                .andExpect(jsonPath("$.data.estimate.methodologyVersion").value("EQ-1"))
                .andExpect(jsonPath("$.data.estimate.status").value("PARTIAL"))
                .andExpect(jsonPath("$.data.estimate.reason").value(nullValue()))
                .andExpect(jsonPath("$.data.estimate.estimatedMovement.changePercent").value("0.3167"))
                .andExpect(jsonPath("$.data.estimate.estimatedMovement.fromPricedPercent").value("0.3000"))
                .andExpect(jsonPath("$.data.estimate.estimatedMovement.assumedPercent").value("0.0167"))
                .andExpect(jsonPath("$.data.estimate.officialNav.value").value("50.1234"))
                .andExpect(jsonPath("$.data.estimate.officialNav.navDate").value("2026-12-23"))
                // 50.1234 x 1.003166667 = 50.282124
                .andExpect(jsonPath("$.data.estimate.indicativeNav.value").value("50.2821"))
                .andExpect(jsonPath("$.data.estimate.indicativeNav.change").value("0.1587"))
                .andExpect(jsonPath("$.data.estimate.basis.tradeDate").value("2026-12-24"))
                .andExpect(jsonPath("$.data.estimate.basis.valuationAt").value(TEN_FORTY_FIVE))
                .andExpect(jsonPath("$.data.estimate.basis.calculatedAt").value("2026-12-24T05:31:00Z"))
                .andExpect(jsonPath("$.data.estimate.basis.oldestPriceAt").value(TEN_FORTY_FIVE))
                .andExpect(jsonPath("$.data.estimate.basis.priceDelayMinutes").value(15))
                .andExpect(jsonPath("$.data.estimate.basis.freshness").value("DELAYED"))
                .andExpect(jsonPath("$.data.estimate.basis.sessionEnded").value(false))
                .andExpect(jsonPath("$.data.estimate.basis.portfolioDate").value("2026-11-30"))
                .andExpect(jsonPath("$.data.estimate.basis.weightBasis").value("DISCLOSED"))
                .andExpect(jsonPath("$.data.estimate.basis.coveragePercent").value("94.7368"))
                .andExpect(jsonPath("$.data.estimate.basis.cashPercent").value("5.0000"))
                .andExpect(jsonPath("$.data.estimate.basis.pricedHoldings").value(2))
                .andExpect(jsonPath("$.data.estimate.basis.unpricedHoldings").value(1))
                .andExpect(jsonPath("$.data.holdings[0].symbol").value("DEMOBANK"))
                .andExpect(jsonPath("$.data.holdings[0].contributionPercent").value("0.5000"))
                .andExpect(jsonPath("$.data.holdings[1].contributionPercent").value("-0.2000"))
                .andExpect(jsonPath("$.data.holdings[2].problem").value("NOT_LISTED"))
                .andExpect(jsonPath("$.data.holdings[2].contributionPercent").value(nullValue()))
                .andExpect(jsonPath("$.data.holdings[2].price").value(nullValue()))
                .andExpect(jsonPath("$.meta.demo").value(true))
                .andExpect(jsonPath("$.meta.disclaimerCode").value("INAV_STANDARD"))
                .andExpect(jsonPath("$.meta.sources[*].name",
                        contains("Simulated prices", "Alpha portfolios (test)", "Test fixture")));
        // The official NAV itself is untouched.
        mvc.perform(get("/api/v1/funds/DEMO-101/nav"))
                .andExpect(jsonPath("$.data.officialNav.value").value("50.1234"));
    }

    /** The same estimate as above, split into its parts. */
    @Test
    void splitsTheEstimateIntoContributionsThatAddUp() throws Exception {
        job.run();

        mvc.perform(get(CONTRIBUTIONS))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=30, public"))
                .andExpect(jsonPath("$.data.estimate.estimatedMovement.changePercent").value("0.3167"))
                .andExpect(jsonPath("$.data.estimate.basis.portfolioDate").value("2026-11-30"))
                .andExpect(jsonPath("$.data.unavailableReason").value(nullValue()))
                .andExpect(jsonPath("$.data.totals.positivePercent").value("0.50000000"))
                .andExpect(jsonPath("$.data.totals.negativePercent").value("-0.20000000"))
                .andExpect(jsonPath("$.data.totals.assumedPercent").value("0.01666667"))
                .andExpect(jsonPath("$.data.totals.totalPercent").value("0.31666667"))
                .andExpect(jsonPath("$.data.totals.movementPercent").value("0.31666667"))
                .andExpect(jsonPath("$.data.totals.differencePercent").value("0.00000000"))
                .andExpect(jsonPath("$.data.totals.tolerancePercent").value("0.00000003"))
                // 0.30% / 90%
                .andExpect(jsonPath("$.data.totals.assumedChangePercent").value("0.3333"))
                .andExpect(jsonPath("$.data.totals.missingWeightPercent").value("5.0000"))
                .andExpect(jsonPath("$.data.topPositive[*].symbol", contains("DEMOBANK")))
                .andExpect(jsonPath("$.data.topNegative[*].contributionPercent", contains("-0.20000000")))
                .andExpect(jsonPath("$.data.others.holdings").value(0))
                .andExpect(jsonPath("$.data.others.contributionPercent").value("0.00000000"))
                .andExpect(jsonPath("$.data.contributions[0].disclosedWeightPercent").value("50.0000"))
                .andExpect(jsonPath("$.data.contributions[0].weightPercent").value("50.0000"))
                .andExpect(jsonPath("$.data.contributions[0].previousClose").value("100.0000"))
                .andExpect(jsonPath("$.data.contributions[0].price").value("101.0000"))
                .andExpect(jsonPath("$.data.contributions[0].priceAt").value(TEN_FORTY_FIVE))
                .andExpect(jsonPath("$.data.contributions[0].changePercent").value("1.0000"))
                .andExpect(jsonPath("$.data.contributions[0].contributionPercent").value("0.50000000"))
                .andExpect(jsonPath("$.data.contributions.length()").value(2))
                .andExpect(jsonPath("$.data.missing[*].problem", contains("NOT_LISTED")))
                .andExpect(jsonPath("$.data.missing[0].contributionPercent").value(nullValue()))
                .andExpect(jsonPath("$.meta.demo").value(true))
                .andExpect(jsonPath("$.meta.disclaimerCode").value("INAV_STANDARD"));
    }

    /** The bank has 50% and rose 1%. The unlisted 5% are software too, so 40 of its 45% have a price. */
    @Test
    void addsUpTheContributionsByIndustry() throws Exception {
        industries("Banks", "Software", "software ");
        job.run();
        mvc.perform(get(CONTRIBUTIONS))
                .andExpect(jsonPath("$.data.industriesComplete").value(true))
                .andExpect(jsonPath("$.data.industries[*].name", contains("Banks", "Software")))
                .andExpect(jsonPath("$.data.industries[*].weightPercent", contains("50.0000", "45.0000")))
                .andExpect(jsonPath("$.data.industries[*].pricedWeightPercent", contains("50.0000", "40.0000")))
                .andExpect(jsonPath("$.data.industries[*].contributionPercent",
                        contains("0.50000000", "-0.20000000")))
                // 40 of 45 is 89%, enough for an average.
                .andExpect(jsonPath("$.data.industries[*].changePercent", contains("1.0000", "-0.5000")))
                .andExpect(jsonPath("$.data.industries[*].unpricedHoldings", contains(0, 1)));
    }

    /** 5 of 95% without an industry are more than 5% of the shares. */
    @Test
    void givesNoIndustriesWhenTooManySharesHaveNone() throws Exception {
        industries("Banks", "Software", null);
        job.run();
        mvc.perform(get(CONTRIBUTIONS))
                .andExpect(jsonPath("$.data.contributions.length()").value(2))
                .andExpect(jsonPath("$.data.industriesComplete").value(false))
                .andExpect(jsonPath("$.data.industries", empty()));
    }

    @Test
    void givesNoContributionsWithoutAnEstimate() throws Exception {
        expectNoContributions("ESTIMATE_UNAVAILABLE", 0);

        jdbc.sql("DELETE FROM stock_price WHERE last_price = 199").update();
        job.run();
        expectNoContributions("ESTIMATE_WITHHELD", 2)
                .andExpect(jsonPath("$.data.missing[*].problem", contains("NO_PRICE", "NOT_LISTED")));

        // Hidden like the estimate itself.
        jdbc.sql("UPDATE data_provider SET can_derive = FALSE WHERE code = 'SYNTHETIC'").update();
        expectNoContributions("ESTIMATE_UNAVAILABLE", 0);
    }

    @Test
    void showsNoContributionsThatDoNotAddUpToTheEstimate() throws Exception {
        job.run();
        jdbc.sql("UPDATE estimate_holding SET contribution = contribution + 0.000001 WHERE contribution > 0").update();
        expectNoContributions("NOT_RECONCILED", 1)
                .andExpect(jsonPath("$.data.estimate.estimatedMovement.changePercent").value("0.3167"));
    }

    @Test
    void movesTheWeightsWhenTheClosesOfTheDisclosureDayAreStored() throws Exception {
        jdbc.sql("UPDATE portfolio_disclosure SET as_of_date = '2026-12-12' WHERE fingerprint = 'test'").update();
        // 12 December was a Saturday, so the closes are those of Friday.
        close("T1", "2026-12-11", "80");
        close("T4", "2026-12-11", "200");
        job.run();

        // 50 x 1.25 = 62.5 and 40 are 102.5 priced. The unlisted share is 5 x 102.5 / 90 = 5.6944, the total 113.1944.
        // (0.625 - 0.2) / 113.1944 = 0.375460% priced, divided by 0.947368.
        mvc.perform(get(FUND))
                .andExpect(jsonPath("$.data.estimate.basis.weightBasis").value("UPDATED"))
                .andExpect(jsonPath("$.data.estimate.estimatedMovement.changePercent").value("0.3963"))
                .andExpect(jsonPath("$.data.holdings[0].weightPercent").value("55.2147"));
        mvc.perform(get(CONTRIBUTIONS))
                .andExpect(jsonPath("$.data.contributions[0].disclosedWeightPercent").value("50.0000"))
                .andExpect(jsonPath("$.data.contributions[0].weightPercent").value("55.2147"));
    }

    /** There is a movement, but no value in rupees, and never one from another NAV. */
    @Test
    void givesOnlyAPercentageWithoutASuitableBase() throws Exception {
        job.run();
        expectNoRupees(IDCW, "PAYOUT_DATA_MISSING");

        jdbc.sql("UPDATE official_nav SET nav_date = '2026-12-22'").update();
        expectNoRupees(FUND, "NO_NAV_OF_PREVIOUS_DAY");
        jdbc.sql("UPDATE official_nav SET nav_date = '2026-12-24'").update();
        expectNoRupees(FUND, "NO_NAV_OF_PREVIOUS_DAY");

        jdbc.sql("UPDATE official_nav SET nav_date = '2026-12-23', provider_code = 'AMFI'").update();
        jdbc.sql("""
                UPDATE data_provider SET can_display = TRUE, evidence_url = 'test', reviewed_by = 'test',
                       reviewed_on = '2026-12-24' WHERE code = 'AMFI'
                """).update();
        expectNoRupees(FUND, "NAV_NOT_PERMITTED");
    }

    @Test
    void withholdsTheEstimateWhenTooFewPricesAreUsable() throws Exception {
        jdbc.sql("DELETE FROM stock_price WHERE last_price = 199").update();
        assertThat(job.run()).isEqualTo(Result.SUCCEEDED);

        mvc.perform(get(FUND))
                .andExpect(jsonPath("$.data.estimate.status").value("WITHHELD"))
                .andExpect(jsonPath("$.data.estimate.reason").value("LOW_COVERAGE"))
                .andExpect(jsonPath("$.data.estimate.estimatedMovement").value(nullValue()))
                .andExpect(jsonPath("$.data.estimate.indicativeNav").value(nullValue()))
                .andExpect(jsonPath("$.data.estimate.officialNav").value(nullValue()))
                // 50 / 95
                .andExpect(jsonPath("$.data.estimate.basis.coveragePercent").value("52.6315"))
                .andExpect(jsonPath("$.data.holdings[1].problem").value("NO_PRICE"));
        assertThat(jdbc.sql("SELECT withheld FROM estimate_run ORDER BY id DESC LIMIT 1").query(Integer.class).single())
                .isEqualTo(2);
    }

    /** The other fund of the category has no portfolio, and the fund of another category gets no record at all. */
    @Test
    void saysForEachFundWhyThereIsNoEstimate() throws Exception {
        job.run();

        mvc.perform(get("/api/v1/funds/indicative-nav").param("schemeCodes", "DEMO-401,DEMO-201,DEMO-301,DEMO-101"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].schemeCode", contains("DEMO-401", "DEMO-201", "DEMO-301", "DEMO-101")))
                .andExpect(jsonPath("$.data[*].status",
                        contains("WITHHELD", "UNAVAILABLE", "UNAVAILABLE", "PARTIAL")))
                .andExpect(jsonPath("$.data[*].reason", contains("NO_PORTFOLIO", "CATEGORY_NOT_SUPPORTED",
                        "CATEGORY_NOT_SUPPORTED", null)))
                .andExpect(jsonPath("$.data[3].indicativeNav.value").value("50.2821"));
        assertThat(count("portfolio_estimate")).isEqualTo(2);
    }

    @Test
    void repeatingARunAddsNothingAndNewPricesAddOneEstimate() throws Exception {
        assertThat(job.run()).isEqualTo(Result.SUCCEEDED);
        assertThat(job.run()).isEqualTo(Result.UP_TO_DATE);
        // A run that failed half-way is repeated, but keeps what it had stored.
        jdbc.sql("UPDATE estimate_run SET status = 'PARTIAL'").update();
        assertThat(job.run()).isEqualTo(Result.SUCCEEDED);
        assertThat(count("portfolio_estimate")).isEqualTo(2);

        clock.set("2026-12-24T05:36:00Z");
        price("T1", "2026-12-24T05:20:00Z", "100", "102");
        price("T4", "2026-12-24T05:20:00Z", "200", "200");
        assertThat(job.run()).isEqualTo(Result.SUCCEEDED);

        mvc.perform(get(FUND + "/history"))
                .andExpect(jsonPath("$.data.tradeDate").value("2026-12-24"))
                .andExpect(jsonPath("$.data.estimates[*].valuationAt",
                        contains(TEN_FORTY_FIVE, "2026-12-24T05:20:00Z")))
                .andExpect(jsonPath("$.data.estimates[*].changePercent", contains("0.3167", "1.0556")));
        mvc.perform(get(FUND + "/history").param("date", "2026-12-23"))
                .andExpect(jsonPath("$.data.unavailableReason").value(nullValue()))
                .andExpect(jsonPath("$.data.estimates", empty()));
        // The earlier estimate keeps only the share without a price.
        assertThat(jdbc.sql("SELECT count(*) FROM estimate_holding").query(Long.class).single()).isEqualTo(4);
    }

    @Test
    void twoRunsNeverOverlap() {
        jdbc.sql("""
                INSERT INTO estimate_run (method_version, price_provider_code, valuation_time, status, started_at,
                                          lease_until)
                VALUES ('EQ-1', 'SYNTHETIC', '2026-12-24T05:10Z', 'RUNNING', '2026-12-24T05:28Z', '2026-12-24T05:33Z')
                """).update();
        assertThat(job.run()).isEqualTo(Result.ALREADY_RUNNING);
        assertThat(count("portfolio_estimate")).isZero();

        clock.set("2026-12-24T05:33:01Z");
        assertThat(job.run()).isEqualTo(Result.SUCCEEDED);
        assertThat(jdbc.sql("SELECT message FROM estimate_run ORDER BY id LIMIT 1").query(String.class).single())
                .isEqualTo("Lease expired");
    }

    /** The first is 09:10, which arrives after the opening. 25 December is a holiday, and 26 December a Saturday. */
    @ParameterizedTest(name = "at {0} with prices up to {1}: {2}")
    @CsvSource({
            "2026-12-24T03:55:00Z, 2026-12-24T03:40:00Z, MARKET_CLOSED",
            "2026-12-24T04:00:00Z, 2026-12-24T03:45:00Z, SUCCEEDED",
            "2026-12-24T10:25:00Z, 2026-12-24T10:10:00Z, SUCCEEDED",
            "2026-12-24T10:27:00Z, 2026-12-24T10:11:00Z, MARKET_CLOSED",
            "2026-12-24T06:00:00Z, 2026-12-24T05:30:00Z, PRICES_STALE",
            "2026-12-25T05:30:00Z, 2026-12-25T05:15:00Z, MARKET_CLOSED",
            "2026-12-26T05:30:00Z, 2026-12-26T05:15:00Z, MARKET_CLOSED",
            "2026-12-28T03:50:00Z, 2026-12-24T10:10:00Z, MARKET_CLOSED",
            "2028-01-03T05:30:00Z, 2028-01-03T05:15:00Z, HOLIDAYS_UNKNOWN"})
    void estimatesOnlyFromPricesOfASession(String now, String pricesAsOf, Result expected) {
        clock.set(now);
        jdbc.sql("DELETE FROM stock_price").update();
        jdbc.sql("DELETE FROM price_feed_state").update();
        price("T1", pricesAsOf, "100", "101");

        assertThat(job.run()).isEqualTo(expected);
    }

    @Test
    void saysHowFreshTheEstimateIs() throws Exception {
        job.run();
        expectFreshness("2026-12-24T05:45:00Z", "DELAYED", false);
        expectFreshness("2026-12-24T05:46:00Z", "STALE", false);
        // Still the last one in the evening, although prices stopped long before the close.
        expectFreshness("2026-12-24T14:00:00Z", "STALE", false);

        clock.set("2026-12-24T10:25:00Z");
        price("T1", "2026-12-24T10:08:00Z", "100", "101");
        price("T4", "2026-12-24T10:08:00Z", "200", "199");
        assertThat(job.run()).isEqualTo(Result.SUCCEEDED);
        expectFreshness("2026-12-24T10:24:00Z", "DELAYED", false);
        expectFreshness("2026-12-24T10:25:00Z", "DELAYED", true);
        // Over the holiday and the weekend, until Monday's first estimate is overdue at 09:45.
        expectFreshness("2026-12-28T04:14:00Z", "DELAYED", true);
        expectFreshness("2026-12-28T04:15:00Z", "STALE", false);
    }

    @Test
    void hidesEstimatesFromRealDataUntilTheMethodIsReleased() throws Exception {
        job.run();
        jdbc.sql("""
                UPDATE data_provider SET synthetic = FALSE, evidence_url = 'test', reviewed_by = 'test',
                       reviewed_on = '2026-12-24' WHERE code IN ('SYNTHETIC', 'ALPHA_PORTFOLIOS')
                """).update();
        expectUnavailable("NOT_RELEASED");
        jdbc.sql("""
                UPDATE estimate_method SET released_on = '2026-12-25', released_by = 'test', evidence_url = 'test'
                """).update();
        expectUnavailable("NOT_RELEASED");
        jdbc.sql("UPDATE estimate_method SET released_on = '2026-12-24'").update();
        mvc.perform(get(FUND)).andExpect(jsonPath("$.data.estimate.status").value("PARTIAL"));
    }

    @Test
    void hidesEstimatesAtOnceWhenARightOrTheApprovalIsWithdrawn() throws Exception {
        job.run();
        for (String right : List.of("can_display", "can_derive")) {
            for (String provider : List.of("SYNTHETIC", "ALPHA_PORTFOLIOS")) {
                jdbc.sql("UPDATE data_provider SET " + right + " = FALSE WHERE code = :code").param("code", provider)
                        .update();
                expectUnavailable("NOT_PERMITTED");
                jdbc.sql("UPDATE data_provider SET " + right + " = TRUE WHERE code = :code").param("code", provider)
                        .update();
            }
        }
        jdbc.sql("DELETE FROM estimate_category").update();
        expectUnavailable("CATEGORY_NOT_SUPPORTED");
    }

    @Test
    void calculatesNothingFromPricesOrPortfoliosWithoutTheRight() throws Exception {
        jdbc.sql("UPDATE data_provider SET can_derive = FALSE WHERE code = 'ALPHA_PORTFOLIOS'").update();
        job.run();
        mvc.perform(get(FUND)).andExpect(jsonPath("$.data.estimate.reason").value("NO_PORTFOLIO"));

        jdbc.sql("UPDATE data_provider SET can_derive = FALSE WHERE code = 'SYNTHETIC'").update();
        assertThat(job.run()).isEqualTo(Result.NO_PRICES);
    }

    /** With a real price source, "no corporate action" must be confirmed. */
    @Test
    void needsAListOfCorporateActionsForRealPrices() throws Exception {
        jdbc.sql("""
                UPDATE data_provider SET synthetic = FALSE, evidence_url = 'test', reviewed_by = 'test',
                       reviewed_on = '2026-12-24' WHERE code = 'SYNTHETIC'
                """).update();
        job.run();
        mvc.perform(get(FUND)).andExpect(jsonPath("$.data.estimate.reason").value("CORPORATE_ACTIONS_UNKNOWN"));

        jdbc.sql("INSERT INTO corporate_action_coverage VALUES ('TEST_FUNDS', '2026-12-24', '2026-12-24')").update();
        jdbc.sql("INSERT INTO corporate_action VALUES ('TEST_FUNDS', 'INE000X01022', '2026-12-24', 'DIVIDEND')").update();
        clock.set("2026-12-24T05:36:00Z");
        price("T1", "2026-12-24T05:20:00Z", "100", "101");
        price("T4", "2026-12-24T05:20:00Z", "200", "199");
        job.run();
        mvc.perform(get(FUND))
                .andExpect(jsonPath("$.data.estimate.reason").value("LOW_COVERAGE"))
                .andExpect(jsonPath("$.data.holdings[1].problem").value("CORPORATE_ACTION"))
                .andExpect(jsonPath("$.data.holdings[1].price").value("199.0000"));
    }

    @Test
    void answersBeforeTheFirstEstimate() throws Exception {
        expectUnavailable("NOT_CALCULATED");
        mvc.perform(get(FUND + "/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unavailableReason").value("NOT_CALCULATED"))
                .andExpect(jsonPath("$.data.tradeDate").value(nullValue()))
                .andExpect(jsonPath("$.data.estimates", empty()));
    }

    @Test
    void validatesInputAndIsReadOnly() throws Exception {
        mvc.perform(get("/api/v1/funds/DEMO-999/indicative-nav")).andExpect(status().isNotFound());
        // A plan of a source that may not be shown.
        mvc.perform(get("/api/v1/funds/DEMO-199/indicative-nav")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/funds/demo/indicative-nav")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/funds/indicative-nav")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/funds/DEMO-999/indicative-nav/contributions")).andExpect(status().isNotFound());
        for (String top : List.of("0", "26", "all")) {
            mvc.perform(get(CONTRIBUTIONS).param("top", top)).andExpect(status().isBadRequest());
        }
        mvc.perform(post(CONTRIBUTIONS)).andExpect(status().isForbidden());
        mvc.perform(get(FUND + "/history").param("date", "yesterday")).andExpect(status().isBadRequest());
        mvc.perform(post(FUND)).andExpect(status().isForbidden());
    }

    /** Of the shares with 50%, 40% and 5%. */
    private void industries(String first, String second, String third) {
        jdbc.sql("""
                        UPDATE portfolio_holding SET industry = CASE weight WHEN 0.5 THEN :first WHEN 0.4 THEN :second
                               ELSE :third END WHERE asset_class = 'EQUITY'
                        """)
                .param("first", first).param("second", second).param("third", third, Types.VARCHAR).update();
    }

    private void expectNoRupees(String address, String reason) throws Exception {
        mvc.perform(get(address))
                .andExpect(jsonPath("$.data.estimate.estimatedMovement.changePercent").value("0.3167"))
                .andExpect(jsonPath("$.data.estimate.indicativeNav").value(nullValue()))
                .andExpect(jsonPath("$.data.estimate.officialNav").value(nullValue()))
                .andExpect(jsonPath("$.data.estimate.indicativeNavUnavailableReason").value(reason));
    }

    private ResultActions expectNoContributions(String reason, int missing) throws Exception {
        return mvc.perform(get(CONTRIBUTIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unavailableReason").value(reason))
                .andExpect(jsonPath("$.data.totals").value(nullValue()))
                .andExpect(jsonPath("$.data.others").value(nullValue()))
                .andExpect(jsonPath("$.data.topPositive", empty()))
                .andExpect(jsonPath("$.data.topNegative", empty()))
                .andExpect(jsonPath("$.data.contributions", empty()))
                .andExpect(jsonPath("$.data.missing.length()").value(missing));
    }

    private ResultActions expectUnavailable(String reason) throws Exception {
        return mvc.perform(get(FUND))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.estimate.status").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.data.estimate.reason").value(reason))
                .andExpect(jsonPath("$.data.estimate.basis").value(nullValue()))
                .andExpect(jsonPath("$.data.estimate.estimatedMovement").value(nullValue()))
                .andExpect(jsonPath("$.data.holdings", empty()));
    }

    private void expectFreshness(String now, String freshness, boolean ended) throws Exception {
        clock.set(now);
        mvc.perform(get(FUND))
                .andExpect(jsonPath("$.data.estimate.basis.freshness").value(freshness))
                .andExpect(jsonPath("$.data.estimate.basis.sessionEnded").value(ended));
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

    private void nav(String schemeCode, String day, String value) {
        jdbc.sql("""
                        INSERT INTO official_nav (scheme_plan_id, nav_date, revision, nav, source_text, is_current,
                                                  large_change, provider_code, received_at, ingestion_run_id)
                        SELECT id, :day, 1, :nav, :text, TRUE, FALSE, 'TEST_FUNDS', now(),
                               (SELECT max(id) FROM ingestion_run)
                        FROM scheme_plan WHERE scheme_code = :code
                        """)
                .param("day", LocalDate.parse(day)).param("nav", new BigDecimal(value)).param("text", value)
                .param("code", schemeCode).update();
    }

    private long count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single();
    }
}
