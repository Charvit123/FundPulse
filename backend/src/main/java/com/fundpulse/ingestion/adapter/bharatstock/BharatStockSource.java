package com.fundpulse.ingestion.adapter.bharatstock;

import com.fundpulse.fund.api.FundWriter.FundRecord;
import com.fundpulse.fund.api.FundWriter.PlanRecord;
import com.fundpulse.holdings.api.AssetClass;
import com.fundpulse.holdings.api.HoldingRecord;
import com.fundpulse.holdings.api.PortfolioRecord;
import com.fundpulse.ingestion.source.FundDataException;
import com.fundpulse.ingestion.source.FundDataSource;
import com.fundpulse.officialnav.api.NavRecord;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpClient.Redirect;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.StreamSupport;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * BharatStock API as documented at https://bharatstockapi.com/reference on 27 December 2026. The free plan allows 40
 * requests a UTC day, so a failed request is not repeated within a run.
 */
@Component
@ConditionalOnProperty(name = "fundpulse.fund-data.provider", havingValue = "BHARATSTOCK")
class BharatStockSource implements FundDataSource {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final int SCHEMES_PER_REQUEST = 500;
    private static final int NAVS_PER_REQUEST = 5000;
    private static final int LINES_PER_PAGE = 100;
    /** More lines than any fund has, so that a wrong page count cannot use up the daily limit. */
    private static final int MOST_PAGES = 10;
    private static final int SIMILAR_NAMES = 5;
    private static final int CRORE_DIGITS = 7;
    private static final Pattern FORMER_NAME = Pattern.compile("(?i)\\s*\\((erstwhile|formerly)\\b[^)]*\\)\\s*$");

    private final BharatStockSettings settings;
    /** Numbers are read as decimals, so that no NAV is rounded. */
    private final JsonMapper json = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();
    /** Redirects are not followed, so that the key goes only to the configured address. */
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(Redirect.NEVER)
            .build();

    BharatStockSource(BharatStockSettings settings) {
        this.settings = settings;
    }

    @Override
    public String providerCode() {
        return "BHARATSTOCK";
    }

    @Override
    public Search find(String fundName) {
        JsonNode answer = get("/v1/mf/schemes?limit=" + SCHEMES_PER_REQUEST + "&q=" + encode(fundName));
        List<JsonNode> rows = rows(answer);
        List<JsonNode> own = rows.stream().filter(row -> fundName.equalsIgnoreCase(text(row, "scheme_name"))).toList();
        if (own.isEmpty()) {
            return new Search(null, rows.stream().map(row -> text(row, "scheme_name")).distinct()
                    .limit(SIMILAR_NAMES).toList());
        }
        // NAVs cost one request for each plan, and only Growth NAVs show the return of a fund.
        List<JsonNode> growth = own.stream().filter(row -> isGrowth(text(row, "option"))).toList();
        JsonNode first = own.getFirst();
        return new Search(new FundRecord(required(first, "scheme_name"), required(first, "amc_name"),
                text(first, "category"), (growth.isEmpty() ? own : growth).stream()
                        .map(row -> new PlanRecord(required(row, "scheme_code"), text(row, "plan"), text(row, "option"),
                                text(row, "isin_growth"), text(row, "isin_div_reinvest")))
                        .toList()), List.of());
    }

    @Override
    public List<NavRecord> navs(String schemeCode, LocalDate from, LocalDate to) {
        JsonNode answer = get("/v1/mf/schemes/" + encode(schemeCode) + "/nav?from=" + from + "&to=" + to + "&limit="
                + NAVS_PER_REQUEST);
        if (!schemeCode.equals(text(answer, "scheme_code"))) {
            throw unusable("The answer is about another scheme code.", null);
        }
        return rows(answer).stream().map(row -> new NavRecord(schemeCode, Set.of(),
                number(row, "nav") == null ? "" : number(row, "nav").toPlainString(), date(required(row, "date")),
                schemeCode + " " + row)).toList();
    }

    /** The list of funds adds a former name, as in "Large Cap Fund (erstwhile Bluechip Fund)", and portfolios may not. */
    @Override
    public Optional<Portfolio> latestPortfolio(String fundName) {
        Optional<Portfolio> found = portfolio(fundName, fundName);
        String shortName = FORMER_NAME.matcher(fundName).replaceFirst("");
        return found.isPresent() || shortName.equals(fundName) ? found : portfolio(fundName, shortName);
    }

    private Optional<Portfolio> portfolio(String fundName, String nameAtSource) {
        String path = "/v1/mf/portfolios/" + encode(nameAtSource) + "/holdings?page_size=" + LINES_PER_PAGE + "&page=";
        JsonNode first = get(path + 1);
        String month = text(first, "portfolio_date");
        if (month == null) {
            return Optional.empty();
        }
        List<JsonNode> pages = new ArrayList<>(List.of(first));
        int count = first.path("pagination").path("total_pages").asInt(1);
        if (count > MOST_PAGES) {
            throw unusable("The portfolio has " + count + " pages.", null);
        }
        for (int page = 2; page <= count; page++) {
            JsonNode next = get(path + page);
            if (!month.equals(text(next, "portfolio_date"))) {
                throw unusable("The portfolio changed while it was read.", null);
            }
            pages.add(next);
        }
        List<JsonNode> lines = pages.stream().flatMap(page -> rows(page).stream()).toList();
        int stated = first.path("pagination").path("total_items").asInt(lines.size());
        if (lines.size() != stated) {
            throw unusable("The portfolio has " + lines.size() + " lines instead of " + stated + ".", null);
        }
        List<HoldingRecord> holdings = new ArrayList<>();
        lines.forEach(line -> holdings.add(holding(holdings.size() + 1, line)));
        // The source gives the first day of the month. The portfolio is the one at the end of that month.
        LocalDate asOf = YearMonth.from(date(month)).atEndOfMonth();
        String published = text(first, "published_at");
        return Optional.of(new Portfolio(new PortfolioRecord(fundName, List.of(fundName), asOf, null, holdings),
                json.writeValueAsBytes(pages), published == null ? null : publishedOn(published)));
    }

    /** The documentation has "Growth", and the real answers of some fund houses have "Growth Option". */
    private static boolean isGrowth(String option) {
        return option != null && option.toLowerCase(Locale.ROOT).startsWith("growth");
    }

    private static HoldingRecord holding(int row, JsonNode line) {
        BigDecimal percent = number(line, "pct_of_aum");
        BigDecimal crore = number(line, "market_value_cr");
        String type = text(line, "instrument_type");
        return new HoldingRecord(row, text(line, "company_name"), text(line, "isin"), assetClass(type), type,
                text(line, "industry"), null, number(line, "quantity"),
                crore == null ? null : crore.movePointRight(CRORE_DIGITS),
                percent == null ? null : percent.movePointLeft(2),
                percent == null ? null : percent.toPlainString() + "%", line.toString());
    }

    /** Null for a type that is not in the documentation. */
    private static AssetClass assetClass(String type) {
        return switch (type == null ? "" : type) {
            case "EQUITY" -> AssetClass.EQUITY;
            case "FOREIGN_EQUITY" -> AssetClass.FOREIGN_EQUITY;
            case "DEBT" -> AssetClass.DEBT;
            case "MONEY_MARKET" -> AssetClass.MONEY_MARKET;
            case "CASH" -> AssetClass.CASH;
            case "MUTUAL_FUND_UNIT" -> AssetClass.MUTUAL_FUND;
            case "DERIVATIVE" -> AssetClass.DERIVATIVE;
            case "COMMODITY", "OTHER" -> AssetClass.OTHER;
            default -> null;
        };
    }

    private JsonNode get(String path) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(settings.url() + path))
                .timeout(settings.timeout()).header("X-API-Key", settings.apiKey()).GET().build();
        HttpResponse<byte[]> response;
        try {
            response = http.send(request, BodyHandlers.ofByteArray());
        } catch (IOException e) {
            throw new FundDataException("BharatStock did not answer.", true, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new FundDataException("Interrupted while waiting for BharatStock.", true, e);
        }
        switch (response.statusCode()) {
            case 200 -> {
                try {
                    return json.readTree(response.body());
                } catch (JacksonException e) {
                    throw unusable("The answer is not valid JSON.", e);
                }
            }
            case 401, 403 -> throw new FundDataException(
                    "BharatStock refused the key. Check FUNDPULSE_BHARATSTOCK_API_KEY.", true, null);
            case 429 -> throw new FundDataException(
                    "The daily request limit of BharatStock is reached. It starts again at 05:30 IST.", true, null);
            default -> throw new FundDataException("BharatStock answered " + response.statusCode() + ".",
                    response.statusCode() >= 500, null);
        }
    }

    private static List<JsonNode> rows(JsonNode answer) {
        JsonNode data = answer.path("data");
        if (!data.isArray()) {
            throw unusable("The answer has no list of data.", null);
        }
        return StreamSupport.stream(data.spliterator(), false).toList();
    }

    /** Null when it is missing or empty. */
    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isString() && !value.stringValue().isBlank() ? value.stringValue().strip() : null;
    }

    private static String required(JsonNode node, String field) {
        String value = text(node, field);
        if (value == null) {
            throw unusable("The field " + field + " is missing.", null);
        }
        return value;
    }

    private static BigDecimal number(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isNumber() ? value.decimalValue() : null;
    }

    private static LocalDate date(String text) {
        try {
            return LocalDate.parse(text);
        } catch (DateTimeException e) {
            throw unusable("A date cannot be read.", e);
        }
    }

    /** A day, or a time that starts with one. Only extra information, so an unreadable one does not matter. */
    private static LocalDate publishedOn(String text) {
        try {
            return LocalDate.parse(text.substring(0, Math.min(10, text.length())));
        } catch (DateTimeException e) {
            return null;
        }
    }

    /** In a path, a space must be %20. */
    private static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static FundDataException unusable(String problem, Throwable cause) {
        return new FundDataException("BharatStock's answer cannot be used. " + problem, false, cause);
    }
}
