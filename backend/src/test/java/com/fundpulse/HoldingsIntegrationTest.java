package com.fundpulse;

import static com.fundpulse.ingestion.adapter.portfolio.PortfolioFiles.portfolio;
import static com.fundpulse.ingestion.adapter.portfolio.PortfolioFiles.row;
import static com.fundpulse.ingestion.adapter.portfolio.PortfolioFiles.sheet;
import static com.fundpulse.ingestion.adapter.portfolio.PortfolioFiles.with;
import static com.fundpulse.ingestion.adapter.portfolio.PortfolioFiles.xlsx;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fundpulse.holdings.api.PortfolioMonitor;
import com.fundpulse.ingestion.api.RejectedData.Kind;
import com.fundpulse.ingestion.api.RejectedData;
import com.fundpulse.shared.api.InvalidInputException;
import com.fundpulse.shared.api.ResourceNotFoundException;
import com.fundpulse.ingestion.adapter.portfolio.PortfolioFiles.Percent;
import com.fundpulse.ingestion.adapter.portfolio.PortfolioFiles.SheetContent;
import com.fundpulse.ingestion.api.PortfolioUpload;
import com.fundpulse.ingestion.api.PortfolioUpload.Result;
import com.fundpulse.ingestion.api.PortfolioUpload.Run;
import com.fundpulse.ingestion.api.PortfolioUpload.Upload;
import java.time.LocalDate;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.transaction.annotation.Transactional;

/** From an uploaded file to the API, with invented funds and portfolios. Rolled back after each test. */
@SpringBootTest(properties = {
        "fundpulse.market-data.provider=SYNTHETIC",
        "fundpulse.admin.token=" + HoldingsIntegrationTest.TOKEN})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import({TestDatabase.class, SyntheticPricesIntegrationTest.FixedTime.class})
@Transactional
@Sql({"/fixtures/fund-master.sql", "/fixtures/holdings.sql"})
class HoldingsIntegrationTest {

    static final String TOKEN = "only-for-tests-0123456789-0123456789";
    private static final String UPLOADS = "/api/v1/admin/portfolio-disclosures";
    private static final String HOLDINGS = "/api/v1/funds/DEMO-101/holdings";
    private static final String FUND = "Alpha Large Cap Fund";

    @Autowired
    PortfolioUpload uploads;
    @Autowired
    RejectedData rejected;
    @Autowired
    PortfolioMonitor monitor;
    @Autowired
    MutableClock clock;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    MockMvc mvc;

    @BeforeEach
    void time() {
        clock.set("2026-12-24T06:00:00Z");
    }

    @Test
    void showsTheLatestPortfolioWithItsDatesAndSource() throws Exception {
        Run run = upload(portfolio("ALC", FUND, "October 31, 2026"), portfolio("ALC2", FUND, "November 30, 2026"));
        assertThat(run.result()).isEqualTo(Result.SUCCEEDED);
        assertThat(run.message()).isEqualTo("Portfolios: 2 new, 0 revised, 0 unchanged, 0 rejected. "
                + "Lines not stored: 0. Sheets skipped: 0");

        mvc.perform(get(HOLDINGS))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=60, public"))
                .andExpect(jsonPath("$.data.disclosure.asOfDate").value("2026-11-30"))
                .andExpect(jsonPath("$.data.disclosure.publishedOn").value("2026-12-08"))
                .andExpect(jsonPath("$.data.disclosure.receivedAt").value("2026-12-24T06:00:00Z"))
                .andExpect(jsonPath("$.data.disclosure.sourceUrl").value("https://alpha.example/portfolio"))
                .andExpect(jsonPath("$.data.disclosure.revised").value(false))
                .andExpect(jsonPath("$.data.disclosure.statedTotalPercent").value("100.0000"))
                .andExpect(jsonPath("$.data.unavailableReason").value(nullValue()))
                .andExpect(jsonPath("$.data.ageDays").value(24))
                .andExpect(jsonPath("$.data.overdue").value(false))
                .andExpect(jsonPath("$.data.summary.totalPercent").value("100.0000"))
                .andExpect(jsonPath("$.data.summary.assetClasses[*].name", contains("EQUITY", "DEBT", "CASH")))
                .andExpect(jsonPath("$.data.summary.assetClasses[*].weightPercent",
                        contains("80.2500", "10.0000", "9.7500")))
                .andExpect(jsonPath("$.data.summary.industries[*].name", contains("Banks", "IT - Software")))
                .andExpect(jsonPath("$.data.holdings.length()").value(5))
                .andExpect(jsonPath("$.data.holdings[0].name").value("Demo Bank Limited"))
                .andExpect(jsonPath("$.data.holdings[0].quantity").value("100000"))
                .andExpect(jsonPath("$.data.holdings[0].marketValue").value("502550000"))
                .andExpect(jsonPath("$.data.holdings[0].weightPercent").value("50.2500"))
                .andExpect(jsonPath("$.data.holdings[4].weightPercent").value("-0.7500"))
                .andExpect(jsonPath("$.meta.demo").value(true))
                .andExpect(jsonPath("$.meta.sources[*].name", contains("Alpha portfolios (test)", "Simulated prices")));
        // Every plan of a fund has the same portfolio.
        mvc.perform(get("/api/v1/funds/DEMO-102/holdings"))
                .andExpect(jsonPath("$.data.disclosure.asOfDate").value("2026-11-30"));
    }

    @Test
    void matchesSharesWithStocksByIsinAndKeepsTheOthers() throws Exception {
        upload(with(portfolio("ALC", FUND, "30 Nov 2026"),
                row("Equity Shares"),
                row("Demo Twice Limited", "INE000X01030", "Banks", 1, 1, new Percent(0.3)),
                row("Demo Wrong Limited", "INE000X01099", "Banks", 1, 1, new Percent(0.2)),
                row("Demo Unlisted Limited", null, null, 1, 1, new Percent(0.1)),
                row("Demo Tiny Limited", "INE000X01048", "banks ", 1, 1, "^")));

        mvc.perform(get(HOLDINGS))
                .andExpect(jsonPath("$.data.holdings[?(@.name == 'Demo Bank Limited')].symbol").value("DEMOBANK"))
                .andExpect(match("Demo Bank Limited", "MATCHED"))
                .andExpect(match("Demo Software Limited", "UNMATCHED"))
                .andExpect(match("Demo Twice Limited", "AMBIGUOUS"))
                .andExpect(match("Demo Wrong Limited", "INVALID_ISIN"))
                .andExpect(match("Demo Unlisted Limited", "NO_ISIN"))
                .andExpect(match("TREPS", "NOT_APPLICABLE"))
                .andExpect(jsonPath("$.data.holdings[?(@.name == 'Demo Wrong Limited')].isin", contains(nullValue())))
                .andExpect(jsonPath("$.data.holdings[?(@.name == 'Demo Wrong Limited')].statedIsin")
                        .value("INE000X01099"))
                // Lines without a weight are last and say what the file shows.
                .andExpect(jsonPath("$.data.holdings[8].weightPercent").value(nullValue()))
                .andExpect(jsonPath("$.data.holdings[8].weightText").value("^"))
                .andExpect(jsonPath("$.data.summary.industries[0].holdings").value(4))
                .andExpect(jsonPath("$.data.summary.industries[2].name").value(nullValue()));

        // A stock that becomes known later is matched without storing the portfolio again.
        jdbc.sql("UPDATE security SET isin = 'INE000X01022' WHERE provider_token = 'T4'").update();
        mvc.perform(get(HOLDINGS)).andExpect(match("Demo Software Limited", "MATCHED"));
    }

    private static ResultMatcher match(String name, String expected) {
        return jsonPath("$.data.holdings[?(@.name == '" + name + "')].stockMatch").value(expected);
    }

    @Test
    void addsNothingWhenTheSamePortfolioComesAgain() {
        // Made once, because a workbook contains the time at which it was made.
        byte[] file = xlsx(portfolio("ALC", FUND, "30 Nov 2026"));
        upload(file);
        assertThat(upload(file).message()).startsWith("Portfolios: 0 new, 0 revised, 1 unchanged");
        // Another file with the same portfolio.
        assertThat(upload(portfolio("Other", FUND, "November 30, 2026")).message())
                .startsWith("Portfolios: 0 new, 0 revised, 1 unchanged");

        assertThat(count("portfolio_disclosure")).isEqualTo(1);
        assertThat(count("portfolio_holding")).isEqualTo(5);
        assertThat(count("disclosure_file")).isEqualTo(2);
    }

    @Test
    void keepsBothVersionsOfARevisedPortfolio() throws Exception {
        upload(portfolio("ALC", FUND, "30 Nov 2026"));
        assertThat(upload(portfolio("ALC", FUND, "30 Nov 2026", 49.25, 31)).message())
                .startsWith("Portfolios: 0 new, 1 revised");

        assertThat(jdbc.sql("SELECT revision || ' ' || is_current FROM portfolio_disclosure ORDER BY revision")
                .query(String.class).list()).containsExactly("1 false", "2 true");
        mvc.perform(get(HOLDINGS))
                .andExpect(jsonPath("$.data.disclosure.revised").value(true))
                .andExpect(jsonPath("$.data.holdings[0].weightPercent").value("49.2500"));
        mvc.perform(get(HOLDINGS + "/history")).andExpect(jsonPath("$.page.totalElements").value(1));
    }

    @Test
    void keepsEarlierPortfoliosInWhateverOrderTheyArrive() throws Exception {
        upload(portfolio("A", FUND, "30 Nov 2026"));
        upload(portfolio("A", FUND, "30 Sep 2026", 40.25, 40), portfolio("B", FUND, "31 Oct 2026"));

        mvc.perform(get(HOLDINGS + "/history?size=2"))
                .andExpect(jsonPath("$.data[*].asOfDate", contains("2026-11-30", "2026-10-31")))
                .andExpect(jsonPath("$.data[0].holdingCount").value(5))
                .andExpect(jsonPath("$.page.totalElements").value(3));
        mvc.perform(get(HOLDINGS + "/history?size=2&page=1"))
                .andExpect(jsonPath("$.data[*].asOfDate", contains("2026-09-30")));
        mvc.perform(get(HOLDINGS + "?asOf=2026-09-30"))
                .andExpect(jsonPath("$.data.disclosure.asOfDate").value("2026-09-30"))
                .andExpect(jsonPath("$.data.latestAsOfDate").value("2026-11-30"))
                .andExpect(jsonPath("$.data.ageDays").value(85))
                .andExpect(jsonPath("$.data.overdue").value(false))
                .andExpect(jsonPath("$.data.holdings[0].weightPercent").value("40.2500"));
        mvc.perform(get(HOLDINGS + "?asOf=2026-08-31")).andExpect(status().isNotFound());
    }

    /** 45 days after 30 November is 14 January. */
    @ParameterizedTest
    @CsvSource({"2027-01-14T10:00:00Z, false", "2027-01-15T10:00:00Z, true"})
    void saysWhenANewerPortfolioShouldHaveArrived(String now, boolean overdue) throws Exception {
        upload(portfolio("A", FUND, "30 Nov 2026"));
        clock.set(now);
        mvc.perform(get(HOLDINGS)).andExpect(jsonPath("$.data.overdue").value(overdue));
    }

    @Test
    void storesTheUsablePortfoliosAndRecordsEveryProblem() {
        Run run = upload(sheet("Index", row("Contents")),
                portfolio("Good", FUND, "30 Nov 2026"),
                portfolio("Unknown", "Alpha New Fund", "30 Nov 2026"),
                // A fund of another fund house, which this source must not change.
                portfolio("Foreign", "beta Small & Mid Fund", "30 Nov 2026"),
                portfolio("Half", "Alpha Liquid Fund", "30 Nov 2026", 10, 10));

        assertThat(run.result()).isEqualTo(Result.PARTIAL);
        assertThat(run.portfolios()).hasSize(1);
        assertThat(jdbc.sql("SELECT sheet_name || ' ' || reason || ' ' || effect FROM disclosure_issue ORDER BY id")
                .query(String.class).list()).containsExactly(
                "Index NO_HOLDINGS_TABLE SHEET_SKIPPED", "Unknown UNKNOWN_SCHEME PORTFOLIO_REJECTED",
                "Foreign UNKNOWN_SCHEME PORTFOLIO_REJECTED", "Half WEIGHTS_DO_NOT_ADD_UP PORTFOLIO_REJECTED");
        assertThat(jdbc.sql("SELECT status || ' ' || records_accepted FROM ingestion_run "
                + "WHERE job = 'PORTFOLIO_DISCLOSURE'").query(String.class).single())
                .isEqualTo("PARTIAL 5");
    }

    @Test
    void readsAStoredFileAgainOnceItsSchemeIsKnown() {
        // Built once, because a spreadsheet contains the time at which it was made.
        byte[] file = xlsx(portfolio("New", "Alpha New Fund", "30 Nov 2026"));
        assertThat(upload(file).result()).isEqualTo(Result.PARTIAL);
        jdbc.sql("UPDATE scheme SET name = 'Alpha New Fund' WHERE name = :name").param("name", FUND).update();

        assertThat(upload(file).result()).isEqualTo(Result.SUCCEEDED);
        assertThat(count("disclosure_issue")).isZero();
        assertThat(count("disclosure_file")).isEqualTo(1);
    }

    @Test
    void anOperatorCanReadAStoredFileAgainUnlessALaterOneIsInUse() {
        jdbc.sql("UPDATE scheme SET name = 'Not known yet' WHERE name = :fund").param("fund", FUND).update();
        assertThat(upload(portfolio("A", FUND, "31 Oct 2026")).result()).isEqualTo(Result.PARTIAL);
        long file = jdbc.sql("SELECT max(id) FROM disclosure_file").query(Long.class).single();
        RejectedData.Entry entry = rejected.list(Kind.PORTFOLIO_DISCLOSURE, 0, 25).entries().getFirst();
        assertThat(entry.fileId()).isEqualTo(file);
        assertThat(entry.reason()).isEqualTo("UNKNOWN_SCHEME");
        assertThat(entry.effect()).isEqualTo("PORTFOLIO_REJECTED");

        jdbc.sql("UPDATE scheme SET name = :fund WHERE name = 'Not known yet'").param("fund", FUND).update();
        assertThat(uploads.readAgain(file).portfolios().getFirst().change().name()).isEqualTo("ADDED");
        assertThat(uploads.readAgain(file).portfolios().getFirst().change().name()).isEqualTo("UNCHANGED");
        assertThat(rejected.list(Kind.PORTFOLIO_DISCLOSURE, 0, 25).total()).isZero();
        assertThat(monitor.snapshot().overdue()).isEqualTo(1);

        clock.set("2026-12-24T07:00:00Z");
        upload(portfolio("A", FUND, "30 Nov 2026"));
        assertThatThrownBy(() -> uploads.readAgain(file)).isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> uploads.readAgain(-1)).isInstanceOf(ResourceNotFoundException.class);
        assertThat(monitor.snapshot().current()).isEqualTo(1);
        assertThat(monitor.snapshot().latestAsOf()).isEqualTo("2026-11-30");
    }

    @Test
    void keepsAFileThatCannotBeRead() {
        Run run = uploads.store(new Upload("ALPHA_PORTFOLIOS", "p.xlsx", new byte[]{1, 2, 3}, null, null));
        assertThat(run.result()).isEqualTo(Result.FAILED);
        assertThat(run.message()).contains("could not be read as an .xls or .xlsx");
        assertThat(jdbc.sql("SELECT content FROM disclosure_file").query(byte[].class).single())
                .containsExactly(1, 2, 3);
    }

    @Test
    void saysWhyAFundHasNoPortfolio() throws Exception {
        String other = "/api/v1/funds/DEMO-401/holdings";
        mvc.perform(get(other))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.disclosure").value(nullValue()))
                .andExpect(jsonPath("$.data.unavailableReason").value("AMC_NOT_COVERED"))
                .andExpect(jsonPath("$.data.ageDays").value(nullValue()))
                .andExpect(jsonPath("$.data.holdings").isEmpty());
        mvc.perform(get(HOLDINGS)).andExpect(jsonPath("$.data.unavailableReason").value("NOT_RECEIVED"));

        upload(portfolio("A", FUND, "30 Nov 2026"));
        jdbc.sql("UPDATE data_provider SET can_display = FALSE WHERE code = 'ALPHA_PORTFOLIOS'").update();
        mvc.perform(get(HOLDINGS))
                .andExpect(jsonPath("$.data.unavailableReason").value("NOT_PERMITTED"))
                .andExpect(jsonPath("$.data.holdings").isEmpty());
        mvc.perform(get(HOLDINGS + "/history")).andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void addsNothingUpWithoutTheRightToCalculate() throws Exception {
        upload(portfolio("A", FUND, "30 Nov 2026"));
        jdbc.sql("UPDATE data_provider SET can_derive = FALSE WHERE code = 'ALPHA_PORTFOLIOS'").update();
        mvc.perform(get(HOLDINGS))
                .andExpect(jsonPath("$.data.summary").value(nullValue()))
                .andExpect(jsonPath("$.data.holdings.length()").value(5));
    }

    @Test
    void storesNothingWithoutPermissionOrASource() {
        jdbc.sql("UPDATE data_provider SET can_store = FALSE WHERE code = 'ALPHA_PORTFOLIOS'").update();
        assertThat(upload(portfolio("A", FUND, "30 Nov 2026")).result()).isEqualTo(Result.NOT_PERMITTED);
        assertThat(uploads.store(new Upload("AMFI", "a", new byte[1], null, null)).result())
                .isEqualTo(Result.NOT_SUPPORTED);
        assertThat(count("disclosure_file")).isZero();
        assertThat(count("ingestion_run WHERE job = 'PORTFOLIO_DISCLOSURE'")).isZero();
    }

    @Test
    void anOperatorCanUploadAFile() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "p.xlsx", null,
                xlsx(portfolio("A", FUND, "30 Nov 2026")));
        mvc.perform(multipart(UPLOADS).file(file).param("provider", "ALPHA_PORTFOLIOS")
                        .param("publishedOn", "2026-12-08").header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.result").value("SUCCEEDED"))
                .andExpect(jsonPath("$.portfolios[0].scheme").value(FUND))
                .andExpect(jsonPath("$.portfolios[0].change").value("ADDED"));

        mvc.perform(multipart(UPLOADS).file(file).param("provider", "ALPHA_PORTFOLIOS")
                        .param("sourceUrl", "http://alpha.example").header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItems("sourceUrl")));
        mvc.perform(multipart(UPLOADS).file(file).param("provider", "ALPHA_PORTFOLIOS"))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @CsvSource({"/api/v1/funds/NONE-1/holdings, 404", "/api/v1/funds/DEMO-503/holdings, 404",
            "/api/v1/funds/DEMO-503/holdings/history, 404", "/api/v1/funds/bad_code/holdings, 400",
            "/api/v1/funds/DEMO-101/holdings?asOf=30-11-2026, 400",
            "/api/v1/funds/DEMO-101/holdings/history?size=101, 400"})
    void refusesUnknownOrHiddenFundsAndInvalidInput(String path, int expected) throws Exception {
        mvc.perform(get(path)).andExpect(status().is(expected));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "UPDATE portfolio_holding SET isin = 'wrong'",
            "UPDATE portfolio_holding SET name = NULL, stated_isin = NULL",
            "UPDATE portfolio_holding SET asset_class = 'STOCKS'",
            "INSERT INTO portfolio_disclosure (scheme_id, as_of_date, revision, is_current, provider_code, file_id, "
                    + "sheet_name, holding_count, fingerprint, received_at, ingestion_run_id) SELECT scheme_id, "
                    + "as_of_date, 2, TRUE, provider_code, file_id, sheet_name, 1, 'x', received_at, ingestion_run_id "
                    + "FROM portfolio_disclosure"})
    void databaseRefusesInconsistentPortfolios(String sql) {
        upload(portfolio("A", FUND, "30 Nov 2026"));
        assertThatThrownBy(() -> jdbc.sql(sql).update()).isInstanceOf(DataIntegrityViolationException.class);
    }

    private Run upload(SheetContent... sheets) {
        return upload(xlsx(sheets));
    }

    private Run upload(byte[] file) {
        return uploads.store(new Upload("ALPHA_PORTFOLIOS", "portfolio.xlsx", file,
                "https://alpha.example/portfolio", LocalDate.of(2026, 12, 8)));
    }

    private long count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single();
    }
}
