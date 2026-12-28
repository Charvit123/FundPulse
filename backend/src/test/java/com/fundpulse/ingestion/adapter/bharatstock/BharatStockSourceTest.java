package com.fundpulse.ingestion.adapter.bharatstock;

import static com.fundpulse.ingestion.adapter.bharatstock.BharatStockServer.line;
import static com.fundpulse.ingestion.adapter.bharatstock.BharatStockServer.nav;
import static com.fundpulse.ingestion.adapter.bharatstock.BharatStockServer.navs;
import static com.fundpulse.ingestion.adapter.bharatstock.BharatStockServer.portfolio;
import static com.fundpulse.ingestion.adapter.bharatstock.BharatStockServer.scheme;
import static com.fundpulse.ingestion.adapter.bharatstock.BharatStockServer.schemes;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.fundpulse.fund.api.FundWriter.PlanRecord;
import com.fundpulse.holdings.api.AssetClass;
import com.fundpulse.holdings.api.HoldingRecord;
import com.fundpulse.ingestion.source.FundDataException;
import com.fundpulse.ingestion.source.FundDataSource.Portfolio;
import com.fundpulse.ingestion.source.FundDataSource.Search;
import com.fundpulse.officialnav.api.NavRecord;
import java.net.URI;
import java.time.Duration;
import java.time.LocalDate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BharatStockSourceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 24);
    private static final String FUND = "Gamma Flexi Cap Fund";

    private BharatStockServer server;
    private BharatStockSource source;

    @BeforeEach
    void start() throws Exception {
        server = new BharatStockServer();
        source = sourceWith(BharatStockServer.KEY);
    }

    @AfterEach
    void stop() {
        server.close();
    }

    private BharatStockSource sourceWith(String key) {
        return new BharatStockSource(new BharatStockSettings(URI.create(server.url()), key, Duration.ofSeconds(5)));
    }

    @Test
    void findsTheGrowthPlansOfTheFundWithExactlyThisName() {
        server.answer("/v1/mf/schemes?", schemes(
                scheme("900301", FUND, "Direct Plan", "Growth Option", "INF000X03014"),
                scheme("900302", FUND, "Direct Plan", "IDCW Option", "INF000X03022"),
                scheme("900399", "Gamma Flexi Cap Fund Series 2", "Direct Plan", "Growth", "INF000X03998")));

        Search found = source.find("gamma flexi cap fund");

        assertThat(found.fund().name()).isEqualTo(FUND);
        assertThat(found.fund().plans()).containsExactly(
                new PlanRecord("900301", "Direct Plan", "Growth Option", "INF000X03014", null));
        assertThat(server.requests()).containsExactly("/v1/mf/schemes?limit=500&q=gamma%20flexi%20cap%20fund");
        assertThat(source.find("Gamma Flexi")).isEqualTo(
                new Search(null, java.util.List.of(FUND, "Gamma Flexi Cap Fund Series 2")));
    }

    @Test
    void readsNavsWithoutRounding() {
        server.answer("/900301/nav", navs("900301", nav("2026-12-24", "1234567.123456789"), nav("2026-12-23", "null")));

        assertThat(source.navs("900301", TODAY.minusDays(9), TODAY)).extracting(NavRecord::value, NavRecord::navDate)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("1234567.123456789", TODAY),
                        org.assertj.core.groups.Tuple.tuple("", TODAY.minusDays(1)));
        assertThat(server.requests())
                .containsExactly("/v1/mf/schemes/900301/nav?from=2026-12-15&to=2026-12-24&limit=5000");
    }

    @Test
    void readsAllPagesOfAPortfolio() {
        server.answer("page=1", portfolio(2, 2, line("Demo One Limited", "INE000X01010", "EQUITY", "12.34", "60.5")));
        server.answer("page=2", portfolio(2, 2, line("Demo payable", null, "NEW_TYPE", "null", "-0.25")));

        Portfolio found = source.latestPortfolio(FUND).orElseThrow();

        assertThat(found.record().asOf()).isEqualTo("2026-11-30");
        assertThat(found.publishedOn()).isEqualTo("2026-12-09");
        HoldingRecord first = found.record().holdings().getFirst();
        assertThat(first.assetClass()).isEqualTo(AssetClass.EQUITY);
        assertThat(first.marketValue()).isEqualByComparingTo("123400000");
        assertThat(first.weight()).isEqualByComparingTo("0.605");
        assertThat(first.weightText()).isEqualTo("60.5%");
        HoldingRecord second = found.record().holdings().getLast();
        assertThat(second.row()).isEqualTo(2);
        assertThat(second.assetClass()).isNull();
        assertThat(second.marketValue()).isNull();
        assertThat(second.weight()).isEqualByComparingTo("-0.0025");
    }

    @Test
    void refusesAnIncompletePortfolio() {
        server.answer("page=1", portfolio(1, 3, line("Demo One Limited", "INE000X01010", "EQUITY", "1", "60.5")));

        assertThat(failure(() -> source.latestPortfolio(FUND))).hasMessageContaining("1 lines instead of 3");
    }

    @Test
    void anUnknownFundHasNoPortfolio() {
        server.answer("page=1", "{\"scheme_name\":\"x\",\"portfolio_date\":null,\"data\":[]}");

        assertThat(source.latestPortfolio("x")).isEmpty();
    }

    @Test
    void findsThePortfolioWithoutTheFormerNameOfTheFund() {
        String name = "Gamma Large Cap Fund (erstwhile Gamma Bluechip Fund)";
        server.answer("Bluechip", "{\"scheme_name\":\"x\",\"portfolio_date\":null,\"data\":[]}");
        server.answer("/Gamma%20Large%20Cap%20Fund/holdings",
                portfolio(1, 1, line("Demo One Limited", "INE000X01010", "EQUITY", "1", "60.5")));

        assertThat(source.latestPortfolio(name).orElseThrow().record().sheet()).isEqualTo(name);
        assertThat(server.requests()).hasSize(2);
    }

    @Test
    void aRefusedKeyAndTheDailyLimitEndTheRun() {
        FundDataException refused = failure(() -> sourceWith("secret-wrong-key").find(FUND));
        assertThat(refused.endsRun()).isTrue();
        assertThat(refused).hasMessageContaining("refused the key").hasMessageNotContaining("secret-wrong-key");

        server.allow(0);
        FundDataException limit = failure(() -> source.find(FUND));
        assertThat(limit.endsRun()).isTrue();
        assertThat(limit).hasMessageContaining("daily request limit");
        assertThat(server.requests()).hasSize(1);
    }

    @Test
    void anUnusableAnswerConcernsOnlyOneFund() {
        server.answer("/v1/mf/schemes?", "<html>");
        assertThat(failure(() -> source.find(FUND)).endsRun()).isFalse();
        server.answer("/v1/mf/schemes?", "{}");
        assertThat(failure(() -> source.find(FUND)).endsRun()).isFalse();
        assertThat(failure(() -> source.navs("1", TODAY, TODAY))).hasMessageContaining("404");
    }

    @ParameterizedTest
    @CsvSource({
            "https://bharatstockapi.com, abc, true, true",
            "http://bharatstockapi.com, abc, true, false",
            "https://bharatstockapi.com, REPLACE_WITH_BHARATSTOCK_API_KEY, false, true",
            "https://bharatstockapi.com, '', false, true"})
    void checksItsSettings(URI url, String key, boolean keySet, boolean secure) {
        BharatStockSettings settings = new BharatStockSettings(url, key, Duration.ofSeconds(1));

        assertThat(settings.isKeySet()).isEqualTo(keySet);
        assertThat(settings.isSecure()).isEqualTo(secure);
        assertThat(settings.toString()).doesNotContain("apiKey");
    }

    private static FundDataException failure(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        return catchThrowableOfType(FundDataException.class, call);
    }
}
