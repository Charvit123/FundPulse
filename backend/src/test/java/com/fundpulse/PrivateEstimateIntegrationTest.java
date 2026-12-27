package com.fundpulse;

import static com.fundpulse.ingestion.adapter.bharatstock.BharatStockServer.line;
import static com.fundpulse.ingestion.adapter.bharatstock.BharatStockServer.nav;
import static com.fundpulse.ingestion.adapter.bharatstock.BharatStockServer.navs;
import static com.fundpulse.ingestion.adapter.bharatstock.BharatStockServer.portfolio;
import static com.fundpulse.ingestion.adapter.bharatstock.BharatStockServer.scheme;
import static com.fundpulse.ingestion.adapter.bharatstock.BharatStockServer.schemes;
import static com.fundpulse.ingestion.adapter.upstox.UpstoxServer.candle;
import static com.fundpulse.ingestion.adapter.upstox.UpstoxServer.event;
import static com.fundpulse.ingestion.adapter.upstox.UpstoxServer.instrument;
import static com.fundpulse.ingestion.adapter.upstox.UpstoxServer.quote;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.fundpulse.inav.domain.EstimateJob;
import com.fundpulse.ingestion.adapter.bharatstock.BharatStockServer;
import com.fundpulse.ingestion.adapter.upstox.UpstoxServer;
import com.fundpulse.ingestion.api.FundDataJob;
import com.fundpulse.ingestion.api.StockPriceJobs;
import com.fundpulse.ingestion.api.StockPriceJobs.Result;
import com.fundpulse.ingestion.api.StockPriceJobs.Run;
import com.fundpulse.ingestion.api.Trigger;
import java.time.LocalDate;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * The setup for one's own computer: from local stand-ins for BharatStock and Upstox to an estimate that is marked as
 * unverified, without any SQL. All funds, stocks and values are invented.
 */
@SpringBootTest(properties = {
        "fundpulse.fund-data.provider=BHARATSTOCK",
        "fundpulse.fund-data-ingestion.funds=Gamma Flexi Cap Fund",
        "fundpulse.bharatstock.api-key=" + BharatStockServer.KEY,
        "fundpulse.market-data.provider=UPSTOX",
        "fundpulse.upstox.token=" + UpstoxServer.TOKEN,
        "fundpulse.upstox.request-gap=PT0S",
        "fundpulse.indicative-nav.show-unverified=true"})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import({TestDatabase.class, SyntheticPricesIntegrationTest.FixedTime.class})
@Transactional
class PrivateEstimateIntegrationTest {

    private static final String ONE = "INE000X01014";
    private static final String TWO = "INE000X01022";
    private static final String ESTIMATE = "/api/v1/funds/900301/indicative-nav";
    private static final String TRADED = "2026-12-24T05:30:30Z";

    private static BharatStockServer fundServer;
    private static UpstoxServer priceServer;

    @Autowired
    FundDataJob fundData;
    @Autowired
    StockPriceJobs prices;
    @Autowired
    EstimateJob estimates;
    @Autowired
    MutableClock clock;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    MockMvc mvc;

    @DynamicPropertySource
    static void sources(DynamicPropertyRegistry registry) throws Exception {
        fundServer = new BharatStockServer();
        priceServer = new UpstoxServer();
        registry.add("fundpulse.bharatstock.url", fundServer::url);
        registry.add("fundpulse.upstox.url", priceServer::url);
        registry.add("fundpulse.upstox.instruments-url", priceServer::instrumentsUrl);
    }

    @AfterAll
    static void stop() {
        fundServer.close();
        priceServer.close();
    }

    /** Thursday 24 December 2026, 11:01 IST. */
    @BeforeEach
    void morning() {
        clock.set("2026-12-24T05:31:00Z");
        fundServer.reset();
        fundServer.answer("/v1/mf/schemes?",
                        schemes(scheme("900301", "Gamma Flexi Cap Fund", "Direct Plan", "Growth", "INF000X03014")))
                .answer("/900301/nav", navs("900301", nav("2026-12-23", "50")))
                .answer("/holdings", portfolio(1, 3,
                        line("Demo One Limited", ONE, "EQUITY", "50", "50"),
                        line("Demo Two Limited", TWO, "EQUITY", "45", "45"),
                        line("Cash", null, "CASH", "5", "5")));
        priceServer.reset();
        priceServer.instruments(instrument(ONE, "DEMOONE", "EQ"), instrument(TWO, "DEMOTWO", "EQ"))
                .quotes(quote(ONE, "DEMOONE", "102", "100", TRADED), quote(TWO, "DEMOTWO", "198", "200", TRADED))
                .events(ONE, event("Dividend", "14 Aug 2025")).events(TWO)
                .candles(ONE, candle("2026-12-23", "100")).candles(TWO, candle("2026-12-23", "200"));
    }

    /** 50% x 2% - 45% x 1% = 0.55%, and 50 x 1.0055 = 50.275. */
    @Test
    void showsAnUnverifiedEstimateFromBothSources() throws Exception {
        fetchFunds();
        assertThat(prices.fetchPrices(null)).satisfies(run -> {
            assertThat(run.message()).isNull();
            assertThat(run.result()).isEqualTo(Result.SUCCEEDED);
        });
        estimates.run();

        mvc.perform(get(ESTIMATE))
                .andExpect(jsonPath("$.data.estimate.status").value("COMPLETE"))
                .andExpect(jsonPath("$.data.estimate.estimatedMovement.changePercent").value("0.5500"))
                .andExpect(jsonPath("$.data.estimate.indicativeNav.value").value("50.2750"))
                .andExpect(jsonPath("$.data.estimate.basis.freshness").value("CURRENT"))
                .andExpect(jsonPath("$.meta.demo").value(false))
                .andExpect(jsonPath("$.meta.disclaimerCode").value("INAV_UNVERIFIED"));
        mvc.perform(get("/api/v1/market/overview"))
                .andExpect(jsonPath("$.data.estimates.unavailableReason").isEmpty())
                .andExpect(jsonPath("$.meta.disclaimerCode").value("INAV_UNVERIFIED"));
    }

    /** Today's price of a split share says nothing beside yesterday's, so half of the fund has no price. */
    @Test
    void leavesOutAShareOnTheDayOfItsSplit() throws Exception {
        priceServer.events(ONE, event("Split", "24 Dec 2026"));
        fetchFunds();
        prices.fetchPrices(null);
        estimates.run();

        mvc.perform(get(ESTIMATE))
                .andExpect(jsonPath("$.data.estimate.status").value("WITHHELD"))
                .andExpect(jsonPath("$.data.estimate.reason").value("LOW_COVERAGE"))
                .andExpect(jsonPath("$.data.holdings[0].problem").value("CORPORATE_ACTION"));
    }

    @Test
    void withholdsEstimatesUntilCorporateActionsCanBeRead() throws Exception {
        priceServer.refuse("/corporate-actions", 503);
        fetchFunds();
        assertThat(prices.fetchPrices(null)).satisfies(run -> {
            assertThat(run.result()).isEqualTo(Result.PARTIAL);
            assertThat(run.accepted()).isEqualTo(2);
            assertThat(run.message()).contains("Corporate actions");
        });
        estimates.run();
        mvc.perform(get(ESTIMATE))
                .andExpect(jsonPath("$.data.estimate.reason").value("CORPORATE_ACTIONS_UNKNOWN"));
    }

    @Test
    void readsCorporateActionsOnceADay() {
        fetchFunds();
        prices.fetchPrices(null);
        clock.set("2026-12-24T05:36:00Z");
        prices.fetchPrices(null);
        assertThat(eventRequests()).isEqualTo(2);

        clock.set("2026-12-25T05:36:00Z");
        prices.fetchDailyPrices(null, null);
        assertThat(eventRequests()).isEqualTo(4);
    }

    @Test
    void storesDailyPrices() {
        fetchFunds();
        Run run = prices.fetchDailyPrices(LocalDate.of(2026, 12, 23), LocalDate.of(2026, 12, 23));
        assertThat(run.result()).isEqualTo(Result.SUCCEEDED);
        assertThat(run.accepted()).isEqualTo(2);
        assertThat(jdbc.sql("""
                        SELECT count(*) FROM stock_daily_price d JOIN security s ON s.id = d.security_id
                        WHERE s.provider_code = 'UPSTOX' AND d.trade_date = '2026-12-23'
                        """).query(Integer.class).single()).isEqualTo(2);
    }

    @Test
    void saysThatFundsMustComeFirst() {
        Run run = prices.fetchPrices(null);
        assertThat(run.result()).isEqualTo(Result.FAILED);
        assertThat(run.message()).contains("No portfolio of a fund is stored yet");
    }

    private long eventRequests() {
        return priceServer.requests().stream().filter(request -> request.contains("/corporate-actions")).count();
    }

    private void fetchFunds() {
        assertThat(fundData.run(Trigger.OPERATOR).result()).isEqualTo(FundDataJob.Result.SUCCEEDED);
    }
}
