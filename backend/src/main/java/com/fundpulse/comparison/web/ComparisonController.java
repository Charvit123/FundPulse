package com.fundpulse.comparison.web;

import com.fundpulse.comparison.domain.ComparedField;
import com.fundpulse.comparison.domain.ComparedField.Reason;
import com.fundpulse.comparison.domain.ComparedField.Unsupported;
import com.fundpulse.comparison.domain.ComparisonService;
import com.fundpulse.comparison.domain.ComparisonService.ComparedFund;
import com.fundpulse.comparison.domain.ComparisonService.Comparison;
import com.fundpulse.comparison.domain.ComparisonService.Portfolio;
import com.fundpulse.comparison.domain.ComparisonWarning;
import com.fundpulse.fund.api.FundCatalog.PlanDescription;
import com.fundpulse.fund.api.OptionType;
import com.fundpulse.fund.api.PlanType;
import com.fundpulse.holdings.api.DisclosedPortfolios.Missing;
import com.fundpulse.holdings.api.PortfolioFigures;
import com.fundpulse.officialnav.api.NavPoint;
import com.fundpulse.overlap.api.PairOverlap;
import com.fundpulse.overlap.api.PortfolioOverlaps.OverlapUnavailable;
import com.fundpulse.overlap.api.PortfolioOverlaps.Pair;
import com.fundpulse.performance.api.FundReturns;
import com.fundpulse.performance.api.FundReturns.ComparedGrowth;
import com.fundpulse.performance.api.FundReturns.GrowthPeriod;
import com.fundpulse.performance.api.FundReturns.PlanReturns;
import com.fundpulse.performance.api.Unavailable;
import com.fundpulse.risk.api.FundRisk;
import com.fundpulse.risk.api.FundRisk.MetricValue;
import com.fundpulse.risk.api.FundRisk.NoMetric;
import com.fundpulse.risk.api.FundRisk.PlanRisk;
import com.fundpulse.risk.api.RiskMetric;
import com.fundpulse.shared.api.ApiResponse;
import com.fundpulse.shared.api.ApiResponse.Meta;
import com.fundpulse.shared.api.InvalidInputException;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.SourceCredits;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/funds/compare")
@Tag(name = "Fund comparison",
        description = "Two to five plans side by side. Differences are described, never ranked, scored or recommended.")
class ComparisonController {

    private static final String DISCLAIMER = "PAST_PERFORMANCE";
    private static final String CODE = "[A-Z0-9-]{1,20}";
    private static final String CODE_MESSAGE = "must be a scheme code";
    private static final String COUNT_MESSAGE = "must have 2 to 5 scheme codes";
    private static final int COMMON_STOCKS_SHOWN = 10;

    private final ComparisonService service;

    ComparisonController(ComparisonService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Two to five plans side by side",
            description = "In the order of the request. warnings says why figures are not like-for-like, and "
                    + "unsupportedFields says what cannot be compared. Unknown codes are listed, and the other funds "
                    + "are still compared. 404 when no code is known.")
    ResponseEntity<ApiResponse<ComparisonView>> compare(
            @RequestParam @Size(min = 2, max = 5, message = COUNT_MESSAGE)
            List<@Pattern(regexp = CODE, message = CODE_MESSAGE) String> schemeCodes,
            @Parameter(description = "Parts of the comparison. All when left out",
                    array = @ArraySchema(schema = @Schema(implementation = ComparedField.class)))
            @RequestParam(defaultValue = "") List<String> fields) {
        Set<ComparedField> asked = parse(fields);
        Comparison comparison = service.compare(schemeCodes, asked);
        return cached(ApiResponse.of(ComparisonView.from(comparison, asked), meta(comparison.sources())));
    }

    @GetMapping("/growth")
    @Operation(summary = "What 100 rupees would have become in each plan, from a common start date",
            description = "From official NAVs of Growth options. MAX goes back as far as every up-to-date plan has "
                    + "NAVs. A plan without values says why. Unknown codes are left out.")
    ResponseEntity<ApiResponse<GrowthView>> growth(
            @RequestParam @Size(min = 2, max = 5, message = COUNT_MESSAGE)
            List<@Pattern(regexp = CODE, message = CODE_MESSAGE) String> schemeCodes,
            @Parameter(schema = @Schema(allowableValues = {"1Y", "3Y", "5Y", "MAX"}))
            @RequestParam(defaultValue = "MAX") String period) {
        GrowthPeriod length = Arrays.stream(GrowthPeriod.values()).filter(value -> value.code().equals(period))
                .findFirst().orElseThrow(() -> new InvalidInputException("period", "must be one of 1Y, 3Y, 5Y, MAX"));
        ComparedGrowth growth = service.growth(schemeCodes, length);
        return cached(ApiResponse.of(GrowthView.from(length, growth), meta(growth.sources())));
    }

    /** Says why a figure cannot be compared, instead of only refusing its name. */
    private static Set<ComparedField> parse(List<String> names) {
        Set<ComparedField> fields = EnumSet.noneOf(ComparedField.class);
        for (String name : names) {
            Arrays.stream(Unsupported.values()).filter(field -> field.name().equals(name)).findFirst()
                    .ifPresent(field -> {
                        throw new InvalidInputException("fields", "cannot have " + field + ": " + field.reason());
                    });
            fields.add(Arrays.stream(ComparedField.values()).filter(field -> field.name().equals(name)).findFirst()
                    .orElseThrow(() -> new InvalidInputException("fields", "must be among "
                            + Arrays.stream(ComparedField.values()).map(Enum::name)
                                    .collect(Collectors.joining(", ")))));
        }
        return fields.isEmpty() ? EnumSet.allOf(ComparedField.class) : fields;
    }

    private static Meta meta(List<DataProvider> sources) {
        Meta meta = SourceCredits.meta(sources);
        return new Meta(meta.demo(), meta.sources(), DISCLAIMER);
    }

    /** One minute, so that data disappears quickly when a source's rights end. */
    private static <T> ResponseEntity<T> cached(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(1)).cachePublic()).body(body);
    }

    private static String text(BigDecimal value) {
        return value == null ? null : value.toPlainString();
    }

    private static String percent(BigDecimal fraction) {
        return fraction == null ? null
                : fraction.movePointRight(2).setScale(4, RoundingMode.HALF_EVEN).toPlainString();
    }

    /**
     * @param fields             the parts that were asked for. The others are null or empty
     * @param unknownSchemeCodes codes that do not exist or may not be shown
     * @param returnsEndDate     the common last day of all returns, or null when there are none
     */
    record ComparisonView(Set<ComparedField> fields, String returnsMethodologyVersion,
            String riskMethodologyVersion, String portfolioMethodologyVersion, LocalDate returnsEndDate, Set<ComparisonWarning> warnings,
            List<String> unknownSchemeCodes, List<ComparedFundView> funds, List<OverlapView> overlaps,
            List<UnsupportedView> unsupportedFields) {

        static ComparisonView from(Comparison comparison, Set<ComparedField> fields) {
            return new ComparisonView(fields, FundReturns.METHODOLOGY, FundRisk.METHODOLOGY,
                    PortfolioFigures.METHODOLOGY,
                    comparison.returnsEndDate(), comparison.warnings(), comparison.unknownCodes(),
                    comparison.funds().stream()
                            .map(fund -> ComparedFundView.from(fund, fields.contains(ComparedField.PORTFOLIO)))
                            .toList(),
                    comparison.overlaps().stream().map(OverlapView::from).toList(),
                    Arrays.stream(Unsupported.values())
                            .map(field -> new UnsupportedView(field, field.reason())).toList());
        }
    }

    record UnsupportedView(Unsupported field, Reason reason) {
    }

    record CodeAndName(String code, String name) {
    }

    /**
     * @param benchmark   the stated benchmark, or null. Its returns are not available
     * @param ended       whether a source says that the fund was closed or merged
     * @param officialNav null when there is none, or it was not asked for
     */
    record ComparedFundView(String schemeCode, String name, CodeAndName amc, ComparedCategoryView category,
            String benchmark, PlanType plan, OptionType option, String planText, String optionText, boolean ended,
            ComparedNavView officialNav, ComparedReturnsView returns, ComparedRiskView risk,
            ComparedPortfolioView portfolio) {

        static ComparedFundView from(ComparedFund fund, boolean withPortfolio) {
            PlanDescription plan = fund.plan();
            return new ComparedFundView(plan.profile().schemeCode(), plan.name(),
                    new CodeAndName(plan.amcCode(), plan.amcName()),
                    plan.category() == null ? null : new ComparedCategoryView(
                            plan.category().code(), plan.category().group(), plan.category().name()),
                    plan.benchmark(), plan.profile().plan(), plan.profile().option(), plan.planText(),
                    plan.optionText(), plan.ended(), ComparedNavView.from(fund.nav()),
                    ComparedReturnsView.from(fund.returns()), ComparedRiskView.from(fund.risk()),
                    withPortfolio ? ComparedPortfolioView.from(fund.portfolio(), fund.missing()) : null);
        }
    }

    record ComparedCategoryView(String code, String group, String name) {
    }

    /** @param value rupees per unit, exactly as published */
    record ComparedNavView(LocalDate navDate, String value) {

        static ComparedNavView from(NavPoint nav) {
            return nav == null ? null : new ComparedNavView(nav.date(), nav.published());
        }
    }

    record ComparedReturnsView(
            LocalDate firstNavDate, Unavailable unavailableReason, List<ComparedPeriodView> periods) {

        static ComparedReturnsView from(PlanReturns returns) {
            return returns == null ? null : new ComparedReturnsView(returns.firstNavDate(), returns.unavailable(),
                    returns.periods().stream().map(result -> new ComparedPeriodView(result.period(), result.start(),
                            result.end(), text(result.percent()), text(result.annualised()), result.largeChange(),
                            result.unavailable())).toList());
        }
    }

    /** @param annualisedReturnPercent CAGR. Null for periods up to one year */
    record ComparedPeriodView(String period, LocalDate startDate, LocalDate endDate, String returnPercent,
            String annualisedReturnPercent, boolean includesLargeNavChange, Unavailable unavailableReason) {
    }

    /** From weekly returns and every NAV up to the last whole week. The metrics are those of RISK-1. */
    record ComparedRiskView(Unavailable unavailableReason, List<ComparedRiskPeriodView> periods) {

        static ComparedRiskView from(PlanRisk risk) {
            return risk == null ? null : new ComparedRiskView(risk.unavailable(), risk.periods().stream()
                    .map(period -> {
                        MetricValue deviation = period.metric(RiskMetric.STANDARD_DEVIATION);
                        return new ComparedRiskPeriodView(period.period().code(), period.start(), period.end(),
                                text(deviation.value()), text(period.metric(RiskMetric.MAXIMUM_DRAWDOWN).value()),
                                period.largeChange(), deviation.unavailable());
                    }).toList());
        }
    }

    /**
     * @param standardDeviationPercent per year
     * @param maximumDrawdownPercent   zero or below
     * @param unavailableReason        why both are missing, or null
     */
    record ComparedRiskPeriodView(String period, LocalDate startDate, LocalDate endDate,
            String standardDeviationPercent, String maximumDrawdownPercent, boolean includesLargeNavChange,
            NoMetric unavailableReason) {
    }

    /**
     * The latest disclosed portfolio. Everything but the reason is null or empty when there is none.
     *
     * @param holdings              lines in the portfolio, including cash
     * @param holdingsWithoutWeight lines that no percentage includes
     * @param securities            positions apart from cash and derivatives
     * @param industries            in the fund house's own words
     */
    record ComparedPortfolioView(LocalDate asOfDate, Long ageDays, Boolean overdue, Missing unavailableReason,
            Integer holdings, Integer holdingsWithoutWeight, Integer securities, String largestPercent,
            String topTenPercent, String equityWithoutIsinPercent, List<ComparedHoldingView> topHoldings,
            List<IndustryView> industries) {

        static ComparedPortfolioView from(Portfolio portfolio, Missing missing) {
            if (portfolio == null) {
                return new ComparedPortfolioView(
                        null, null, null, missing, null, null, null, null, null, null, List.of(), List.of());
            }
            var figures = portfolio.figures();
            return new ComparedPortfolioView(portfolio.asOf(), portfolio.ageDays(), portfolio.overdue(), null,
                    figures.lines(), figures.linesWithoutWeight(), figures.securities(), percent(figures.largest()),
                    percent(figures.topTen()), percent(figures.equityWithoutIsin()),
                    figures.top().stream().map(position -> new ComparedHoldingView(
                            position.name(), position.isin(), percent(position.weight()))).toList(),
                    figures.industries().stream().map(industry -> new IndustryView(
                            industry.name(), percent(industry.weight()))).toList());
        }
    }

    record ComparedHoldingView(String name, String isin, String weightPercent) {
    }

    /** @param name null for shares whose industry is not given */
    record IndustryView(String name, String weightPercent) {
    }

    /**
     * @param overlapPercent            sum of the smaller of the two weights of each common Indian share
     * @param unavailableReason         null when there is a percentage
     * @param sameFund                  whether both are plans of one fund, with one portfolio
     * @param commonStocks              number of shares that both hold, with known weights
     * @param commonStocksWithoutWeight shares that both hold but that are not in the percentage
     * @param largestCommonStocks       up to ten, the largest shared weight first
     */
    record OverlapView(String firstSchemeCode, String secondSchemeCode, String overlapPercent,
            OverlapUnavailable unavailableReason, boolean sameFund, int commonStocks, int commonStocksWithoutWeight,
            List<CommonStockView> largestCommonStocks) {

        static OverlapView from(Pair pair) {
            PairOverlap overlap = pair.overlap();
            if (pair.unavailable() != null) {
                return new OverlapView(pair.first(), pair.second(), null, pair.unavailable(), pair.sameFund(), 0, 0,
                        List.of());
            }
            return new OverlapView(pair.first(), pair.second(), percent(overlap.weight()), null, pair.sameFund(),
                    overlap.stocks().size(), overlap.withoutWeight(),
                    overlap.stocks().stream().limit(COMMON_STOCKS_SHOWN).map(stock -> new CommonStockView(
                            stock.name(), stock.isin(), percent(stock.firstWeight()),
                            percent(stock.secondWeight()))).toList());
        }
    }

    record CommonStockView(String name, String isin, String firstWeightPercent, String secondWeightPercent) {
    }

    /** @param startDate the common day on which every line should start, or null when there are none */
    record GrowthView(String methodologyVersion, String period, LocalDate startDate, LocalDate endDate,
            List<GrowthLineView> plans) {

        static GrowthView from(GrowthPeriod period, ComparedGrowth growth) {
            return new GrowthView(FundReturns.METHODOLOGY, period.code(), growth.startDate(), growth.endDate(),
                    growth.plans().stream().map(plan -> new GrowthLineView(plan.schemeCode(), plan.unavailable(),
                            plan.largeChange(), plan.points().stream().map(point -> new GrowthPointView(
                                    point.day(), text(point.value()))).toList())).toList());
        }
    }

    /** @param points oldest first, starting at 100 */
    record GrowthLineView(String schemeCode, Unavailable unavailableReason, boolean includesLargeNavChange,
            List<GrowthPointView> points) {
    }

    record GrowthPointView(LocalDate navDate, String value) {
    }
}
