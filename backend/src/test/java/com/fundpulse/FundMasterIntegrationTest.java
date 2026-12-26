package com.fundpulse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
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
import org.springframework.transaction.annotation.Transactional;

/** Fund master endpoints on invented funds. The fixture is rolled back after each test. */
@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(TestDatabase.class)
@Transactional
@Sql("/fixtures/fund-master.sql")
class FundMasterIntegrationTest {

    private static final String LARGE_CAP = "Alpha Large Cap Fund";
    private static final String LIQUID = "Alpha Liquid Fund";
    private static final String SERIES = "Alpha 100% Series_1";
    private static final String SMALL_MID = "beta Small & Mid Fund";

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcClient jdbc;

    @Test
    void listsOneEntryPerSchemeWithItsPlansAndSource() throws Exception {
        mvc.perform(get("/api/v1/funds"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=60, public"))
                .andExpect(jsonPath("$.page.totalElements").value(4))
                .andExpect(jsonPath("$.page.size").value(25))
                .andExpect(jsonPath("$.data[1].name").value(LARGE_CAP))
                .andExpect(jsonPath("$.data[1].amc.code").value("demo-alpha"))
                .andExpect(jsonPath("$.data[1].category.group").value("Equity Scheme"))
                .andExpect(jsonPath("$.data[1].plans[*].schemeCode", contains("DEMO-101", "DEMO-102")))
                .andExpect(jsonPath("$.meta.demo").value(true))
                .andExpect(jsonPath("$.meta.sources[*].name", contains("Test fixture")))
                .andExpect(jsonPath("$.meta.sources[0].delayMinutes").value(nullValue()));
    }

    /** The fixture has a fund behind each kind of row that comes from a source without display rights. */
    @Test
    void showsNothingFromASourceWithoutDisplayRights() throws Exception {
        assertThat(names("")).containsExactly(SERIES, LARGE_CAP, LIQUID, SMALL_MID);
        assertThat(names("q=hidden")).isEmpty();
        for (String code : List.of("DEMO-199", "DEMO-501", "DEMO-502", "DEMO-503", "DEMO-504")) {
            assertThat(names("q=" + code)).as(code).isEmpty();
            mvc.perform(get("/api/v1/funds/" + code)).andExpect(status().isNotFound());
        }
        mvc.perform(get("/api/v1/amcs/hidden")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/funds/DEMO-201"))
                .andExpect(jsonPath("$.data.benchmark").value(nullValue()));

        jdbc.sql("UPDATE data_provider SET rights_end_on = DATE '2020-01-01' WHERE code = 'TEST_FUNDS'").update();
        assertThat(names("")).isEmpty();
        mvc.perform(get("/api/v1/amcs")).andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(get("/api/v1/fund-categories")).andExpect(jsonPath("$.data").isEmpty());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            large ALPHA       | Alpha Large Cap Fund
            fund  demo   beta | beta Small & Mid Fund
            small & mid       | beta Small & Mid Fund
            100%              | Alpha 100% Series_1
            s_1               | Alpha 100% Series_1
            demo-102          | Alpha Large Cap Fund
            inf000x01045      | Alpha Liquid Fund
            """)
    void findsByWordsCodeAndIsin(String text, String fund) throws Exception {
        assertThat(search(text)).containsExactly(fund);
    }

    @ParameterizedTest
    @ValueSource(strings = {"alpha beta", "DEMO-10", "%%", "a_p", "\\", "' OR 1=1 --"})
    void findsNothingForOtherText(String text) throws Exception {
        assertThat(search(text)).isEmpty();
    }

    @Test
    void listsOnlyThePlanWhoseCodeOrIsinWasSearched() throws Exception {
        mvc.perform(get("/api/v1/funds").param("q", "INF000X01037"))
                .andExpect(jsonPath("$.data[0].plans[*].schemeCode", contains("DEMO-102")));
    }

    @Test
    void filters() throws Exception {
        assertThat(names("amc=demo-beta")).containsExactly(SMALL_MID);
        assertThat(names("amc=demo-beta,demo-alpha&category=equity-large-cap")).containsExactly(LARGE_CAP, SMALL_MID);
        assertThat(names("category=no-such-category")).isEmpty();
        assertThat(names("status=ACTIVE")).containsExactly(LARGE_CAP, SMALL_MID);
        assertThat(names("status=MERGED")).containsExactly(SERIES);
        // Large Cap has a direct plan and an IDCW option, but no plan that is both.
        assertThat(names("plan=DIRECT&option=IDCW")).containsExactly(LIQUID);
        mvc.perform(get("/api/v1/funds?plan=REGULAR"))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].plans[*].schemeCode", contains("DEMO-102")));
    }

    @Test
    void sortsWithMissingValuesLastInBothDirections() throws Exception {
        assertThat(names("direction=DESC")).containsExactly(SMALL_MID, LIQUID, LARGE_CAP, SERIES);
        assertThat(names("sort=AMC&direction=DESC")).containsExactly(SMALL_MID, SERIES, LARGE_CAP, LIQUID);
        assertThat(names("sort=CATEGORY")).containsExactly(LARGE_CAP, SMALL_MID, LIQUID, SERIES);
        assertThat(names("sort=CATEGORY&direction=DESC")).containsExactly(LIQUID, LARGE_CAP, SMALL_MID, SERIES);
    }

    @Test
    void pages() throws Exception {
        assertThat(names("size=3")).containsExactly(SERIES, LARGE_CAP, LIQUID);
        assertThat(names("size=3&page=1")).containsExactly(SMALL_MID);
        mvc.perform(get("/api/v1/funds?size=3&page=9"))
                .andExpect(jsonPath("$.data").isEmpty())
                .andExpect(jsonPath("$.page.number").value(9))
                .andExpect(jsonPath("$.page.totalElements").value(4));
    }

    @Test
    void describesOneFundFromAnyOfItsCodes() throws Exception {
        mvc.perform(get("/api/v1/funds/DEMO-102"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").doesNotExist())
                .andExpect(jsonPath("$.data.name").value(LARGE_CAP))
                .andExpect(jsonPath("$.data.benchmark").value("Demo 100 TRI"))
                .andExpect(jsonPath("$.data.structure").value("OPEN_ENDED"))
                .andExpect(jsonPath("$.data.launchDate").value("2013-01-01"))
                .andExpect(jsonPath("$.data.sourceAsOf").value("2026-12-24"))
                .andExpect(jsonPath("$.data.plans.length()").value(2))
                .andExpect(jsonPath("$.data.plans[1].plan").value("REGULAR"))
                .andExpect(jsonPath("$.data.plans[1].option").value("IDCW"))
                .andExpect(jsonPath("$.data.plans[1].optionText").value("IDCW Option"))
                .andExpect(jsonPath("$.data.plans[1].isin").value("INF000X01029"))
                .andExpect(jsonPath("$.data.plans[1].isinReinvestment").value("INF000X01037"));
    }

    @Test
    void leavesUnknownFactsNullAndNamesTheSuccessorOfAMergedFund() throws Exception {
        mvc.perform(get("/api/v1/funds/DEMO-301"))
                .andExpect(jsonPath("$.data.status").value("MERGED"))
                .andExpect(jsonPath("$.data.statusAsOf").value("2026-03-31"))
                .andExpect(jsonPath("$.data.mergedInto").value(LARGE_CAP))
                .andExpect(jsonPath("$.data.category").value(nullValue()))
                .andExpect(jsonPath("$.data.plans[0].plan").value(nullValue()))
                .andExpect(jsonPath("$.data.plans[0].option").value(nullValue()));
        mvc.perform(get("/api/v1/funds/DEMO-201")).andExpect(jsonPath("$.data.status").value(nullValue()));
    }

    @Test
    void listsAmcsAndCategories() throws Exception {
        mvc.perform(get("/api/v1/amcs"))
                .andExpect(jsonPath("$.data[*].code", contains("demo-alpha", "demo-beta")))
                .andExpect(jsonPath("$.data[*].schemeCount", contains(3, 1)));
        mvc.perform(get("/api/v1/amcs/demo-alpha"))
                .andExpect(jsonPath("$.data.websiteUrl").value("https://alpha.example"))
                .andExpect(jsonPath("$.data.schemeCount").value(3));
        mvc.perform(get("/api/v1/fund-categories"))
                .andExpect(jsonPath("$.data[*].code", contains("debt-liquid", "equity-large-cap", "growth")))
                .andExpect(jsonPath("$.data[2].validTo").value("2026-06-30"));
    }

    @ParameterizedTest
    @CsvSource({
            "size=101, size", "size=0, size", "page=-1, page", "amc=Bad!, amc", "category=A, category",
            "plan=direct, plan", "option=DIVIDEND, option", "status=OLD, status", "sort=nav, sort",
            "direction=UP, direction", "q=a%00b, q"})
    void namesTheInvalidInput(String query, String field) throws Exception {
        mvc.perform(get(java.net.URI.create("/api/v1/funds?" + query)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value(field));
    }

    @Test
    void explainsTheAllowedValuesAndLimits() throws Exception {
        mvc.perform(get("/api/v1/funds?plan=direct"))
                .andExpect(jsonPath("$.detail").value("plan must be one of DIRECT, REGULAR."));
        mvc.perform(get("/api/v1/funds").param("q", "x".repeat(101))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/funds/bad_code")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/funds")).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "INSERT INTO scheme_plan (scheme_id, scheme_code, provider_code, source_as_of) "
                    + "SELECT scheme_id, scheme_code, provider_code, source_as_of FROM scheme_plan LIMIT 1",
            "UPDATE scheme_plan SET isin = 'INF123' WHERE scheme_code = 'DEMO-101'",
            "UPDATE scheme_plan SET plan_type = 'OTHER' WHERE scheme_code = 'DEMO-101'",
            "UPDATE scheme SET merged_into_scheme_id = id WHERE status = 'MERGED'",
            "UPDATE scheme SET status = NULL, status_as_of = NULL WHERE status = 'MERGED'",
            "UPDATE scheme SET status_as_of = NULL WHERE status = 'ACTIVE'",
            "UPDATE amc SET website_url = 'javascript:alert(1)'",
            "UPDATE data_provider SET can_display = TRUE WHERE code = 'AMFI'"})
    void databaseRefusesInconsistentRows(String sql) {
        assertThatThrownBy(() -> jdbc.sql(sql).update()).isInstanceOf(DataIntegrityViolationException.class);
    }

    private List<String> names(String query) throws Exception {
        return JsonPath.read(mvc.perform(get("/api/v1/funds?" + query)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.data[*].name");
    }

    private List<String> search(String text) throws Exception {
        return JsonPath.read(mvc.perform(get("/api/v1/funds").param("q", text)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.data[*].name");
    }
}
