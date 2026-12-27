package com.fundpulse;

import static com.fundpulse.ingestion.adapter.bharatstock.BharatStockServer.line;
import static com.fundpulse.ingestion.adapter.bharatstock.BharatStockServer.nav;
import static com.fundpulse.ingestion.adapter.bharatstock.BharatStockServer.navs;
import static com.fundpulse.ingestion.adapter.bharatstock.BharatStockServer.portfolio;
import static com.fundpulse.ingestion.adapter.bharatstock.BharatStockServer.scheme;
import static com.fundpulse.ingestion.adapter.bharatstock.BharatStockServer.schemes;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.fundpulse.fund.api.FundWriter;
import com.fundpulse.ingestion.adapter.bharatstock.BharatStockServer;
import com.fundpulse.ingestion.api.FundDataJob;
import com.fundpulse.ingestion.api.FundDataJob.Result;
import com.fundpulse.ingestion.api.FundDataJob.Run;
import com.fundpulse.ingestion.api.OfficialNavControl;
import com.fundpulse.ingestion.api.Trigger;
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

/** From a local stand-in for BharatStock to the API, with invented funds and values. */
@SpringBootTest(properties = {
        "fundpulse.fund-data.provider=BHARATSTOCK",
        "fundpulse.fund-data-ingestion.funds=Gamma Flexi Cap Fund",
        "fundpulse.bharatstock.api-key=" + BharatStockServer.KEY})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import({TestDatabase.class, SyntheticPricesIntegrationTest.FixedTime.class})
@Transactional
class FundDataIntegrationTest {

    private static final String FUND = "Gamma Flexi Cap Fund";

    private static BharatStockServer server;

    @Autowired
    FundDataJob job;
    @Autowired
    FundWriter funds;
    @Autowired
    OfficialNavControl navs;
    @Autowired
    MutableClock clock;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    MockMvc mvc;

    @DynamicPropertySource
    static void source(DynamicPropertyRegistry registry) throws Exception {
        server = new BharatStockServer();
        registry.add("fundpulse.bharatstock.url", server::url);
    }

    @AfterAll
    static void stop() {
        server.close();
    }

    /** Thursday 24 December 2026, 21:00 IST. The NAV of the 23rd should have arrived. */
    @BeforeEach
    void evening() {
        clock.set("2026-12-24T15:30:00Z");
        server.reset();
        server.answer("/v1/mf/schemes?", schemes(
                        scheme("900301", FUND, "Direct Plan", "Growth", "INF000X03014"),
                        scheme("900303", FUND, "Regular Plan", "Growth", "INF000X03030")))
                .answer("/900301/nav", navs("900301", nav("2026-12-23", "31.45"), nav("2026-12-22", "31.4")))
                .answer("/900303/nav", navs("900303", nav("2026-12-23", "29.1")))
                .answer("/holdings", portfolio(1, 2,
                        line("Demo One Limited", "INE000X01010", "EQUITY", "60", "60"),
                        line("Cash", null, "CASH", "40", "40")));
    }

    @Test
    void storesTheFundItsNavsAndItsPortfolio() throws Exception {
        Run run = run();

        assertThat(run.message()).isNull();
        assertThat(run.result()).isEqualTo(Result.SUCCEEDED);
        assertThat(server.requests()).hasSize(4);
        mvc.perform(get("/api/v1/funds/900301/nav"))
                .andExpect(jsonPath("$.data.officialNav.value").value("31.45"))
                .andExpect(jsonPath("$.meta.demo").value(false))
                .andExpect(jsonPath("$.meta.sources[0].attribution").value("Data via BharatStock API"));
        mvc.perform(get("/api/v1/funds/900301/holdings"))
                .andExpect(jsonPath("$.data.disclosure.asOfDate").value("2026-11-30"));
        assertThat(jdbc.sql("""
                        SELECT a.code || ' ' || c.code || ' ' || s.structure || ' ' || p.plan_type || ' ' || p.option_type
                        FROM scheme_plan p JOIN scheme s ON s.id = p.scheme_id JOIN amc a ON a.id = s.amc_id
                        JOIN fund_category c ON c.id = s.category_id WHERE p.scheme_code = '900303'""")
                .query(String.class).single())
                .isEqualTo("demo-gamma equity-scheme-flexi-cap-fund OPEN_ENDED REGULAR GROWTH");
        assertThat(navs.health().provider()).isEqualTo("BHARATSTOCK");
    }

    @Test
    void asksOnlyForWhatShouldExistAndIsMissing() {
        run();
        server.allow(99);

        assertThat(run().result()).isEqualTo(Result.NOTHING_TO_DO);
        assertThat(server.requests()).isEmpty();

        // The next day, the NAV of the 24th is due.
        clock.set("2026-12-25T06:00:00Z");
        server.answer("/900301/nav", navs("900301", nav("2026-12-24", "31.5"), nav("2026-12-23", "31.44")));
        server.answer("/900303/nav", navs("900303", nav("2026-12-24", "29.2")));
        assertThat(run().result()).isEqualTo(Result.SUCCEEDED);
        assertThat(server.requests()).hasSize(2).first().asString().contains("from=2026-12-13&to=2026-12-25");
        // The 23rd was corrected, and both versions stay.
        assertThat(jdbc.sql("SELECT count(*) FROM official_nav WHERE provider_code = 'BHARATSTOCK'")
                .query(Integer.class).single()).isEqualTo(6);

        // From the 11th of a month, the portfolio of the month before is due.
        clock.set("2027-01-10T06:30:00Z");
        server.allow(99);
        run();
        assertThat(server.requests()).noneMatch(request -> request.contains("/holdings"));
        clock.set("2027-01-11T06:30:00Z");
        run();
        assertThat(server.requests()).anyMatch(request -> request.contains("/holdings"));
    }

    @Test
    void continuesInALaterRunAfterTheDailyLimit() {
        server.allow(2);
        Run cut = run();
        assertThat(cut.result()).isEqualTo(Result.PARTIAL);
        assertThat(cut.message()).contains("daily request limit");

        server.allow(99);
        assertThat(run().result()).isEqualTo(Result.SUCCEEDED);
        assertThat(server.requests()).hasSize(2);
    }

    @Test
    void namesSimilarFundsWhenThereIsNone() {
        server.answer("/v1/mf/schemes?",
                schemes(scheme("900301", "Gamma Flexi Cap Fund II", "Direct Plan", "Growth", "INF000X03014")));

        assertThat(run().message()).contains("no fund with exactly this name", "Similar: Gamma Flexi Cap Fund II.");
        assertThat(funds.fundsFrom("BHARATSTOCK")).isEmpty();
    }

    @Test
    void fetchesNothingWithoutTheRightToStore() {
        jdbc.sql("UPDATE data_provider SET can_store = FALSE WHERE code = 'BHARATSTOCK'").update();

        assertThat(run().result()).isEqualTo(Result.NOT_PERMITTED);
        assertThat(server.requests()).isEmpty();
    }

    private Run run() {
        return job.run(Trigger.OPERATOR);
    }
}
