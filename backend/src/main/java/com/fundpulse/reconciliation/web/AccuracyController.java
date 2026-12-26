package com.fundpulse.reconciliation.web;

import com.fundpulse.fund.api.FundCatalog.PlanDescription;
import com.fundpulse.inav.api.FinishedEstimates.FinishedEstimate;
import com.fundpulse.reconciliation.domain.AccuracyFigures.Day;
import com.fundpulse.reconciliation.domain.AccuracyFigures.GroupName;
import com.fundpulse.reconciliation.domain.AccuracyFigures.Summary;
import com.fundpulse.reconciliation.domain.AccuracyFigures;
import com.fundpulse.reconciliation.domain.AccuracyPeriod;
import com.fundpulse.reconciliation.domain.AccuracyReader.FundFigures;
import com.fundpulse.reconciliation.domain.AccuracyReader.FundList;
import com.fundpulse.reconciliation.domain.AccuracyReader.Overview;
import com.fundpulse.reconciliation.domain.AccuracyReader.PlanAccuracy;
import com.fundpulse.reconciliation.domain.AccuracyReader.Query;
import com.fundpulse.reconciliation.domain.AccuracyReader.Scope;
import com.fundpulse.reconciliation.domain.AccuracyReader.Unavailable;
import com.fundpulse.reconciliation.domain.AccuracyResult;
import com.fundpulse.reconciliation.domain.AccuracyService;
import com.fundpulse.reconciliation.domain.AccuracyStatistics.ErrorSize;
import com.fundpulse.reconciliation.domain.AccuracyStatistics;
import com.fundpulse.reconciliation.domain.EstimateBasis;
import com.fundpulse.reconciliation.domain.Exclusion;
import com.fundpulse.reconciliation.domain.NavComparison;
import com.fundpulse.shared.api.ApiResponse;
import com.fundpulse.shared.api.ApiResponse.Meta;
import com.fundpulse.shared.api.InvalidInputException;
import com.fundpulse.shared.api.PageInfo;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.SourceCredits;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "iNAV accuracy", description = "Estimates of finished days beside the official NAVs that were published "
        + "later. The past error of an estimate does not limit its error in future.")
class AccuracyController {

    private static final String DISCLAIMER = "INAV_STANDARD";
    private static final String CODE = "[A-Z0-9-]{1,20}";
    private static final String CATEGORY = "[a-z0-9-]{1,60}";
    private static final String METHOD = "[A-Z0-9-]{1,20}";

    private final AccuracyService accuracy;

    AccuracyController(AccuracyService accuracy) {
        this.accuracy = accuracy;
    }

    @GetMapping("/estimation-accuracy")
    @Operation(summary = "Error of the estimates over all funds, by day, coverage and age of the portfolio",
            description = "Errors are percent of the official NAV with 4 decimals. statistics is null with fewer than 20 "
                    + "trading days. Every excluded day is counted with its reason.")
    ResponseEntity<ApiResponse<OverviewView>> overview(
            @RequestParam(defaultValue = "LAST_INTRADAY") EstimateBasis basis,
            @Parameter(schema = @Schema(allowableValues = {"1M", "3M", "6M", "1Y"}))
            @RequestParam(defaultValue = "3M") String period,
            @RequestParam(required = false) @Pattern(regexp = CATEGORY, message = "must be a category code") String category,
            @RequestParam(required = false) @Pattern(regexp = METHOD, message = "must be a method version") String method) {
        Overview overview = accuracy.overview(query(basis, period, category, method, false));
        return cached(ApiResponse.of(OverviewView.from(overview), meta(overview.sources())));
    }

    @GetMapping("/estimation-accuracy/funds")
    @Operation(summary = "The same figures for each fund, sorted by name")
    ResponseEntity<ApiResponse<List<FundView>>> funds(
            @RequestParam(defaultValue = "LAST_INTRADAY") EstimateBasis basis,
            @Parameter(schema = @Schema(allowableValues = {"1M", "3M", "6M", "1Y"}))
            @RequestParam(defaultValue = "3M") String period,
            @RequestParam(required = false) @Pattern(regexp = CATEGORY, message = "must be a category code") String category,
            @RequestParam(required = false) @Pattern(regexp = METHOD, message = "must be a method version") String method,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int size) {
        FundList list = accuracy.funds(query(basis, period, category, method, false), page, size);
        return cached(ApiResponse.page(list.funds().stream().map(FundView::from).toList(),
                new PageInfo(page, size, list.total()), meta(list.sources())));
    }

    @GetMapping("/funds/{schemeCode}/estimation-accuracy")
    @Operation(summary = "Error of the estimates of one plan, with every day",
            description = "Each day has the estimate, the official NAV of the same day and the difference, or the reason "
                    + "why the day is excluded.")
    ResponseEntity<ApiResponse<PlanView>> plan(
            @PathVariable @Pattern(regexp = CODE, message = "must be a scheme code") String schemeCode,
            @RequestParam(defaultValue = "LAST_INTRADAY") EstimateBasis basis,
            @Parameter(schema = @Schema(allowableValues = {"1M", "3M", "6M", "1Y"}))
            @RequestParam(defaultValue = "3M") String period,
            @RequestParam(required = false) @Pattern(regexp = METHOD, message = "must be a method version") String method) {
        PlanAccuracy plan = accuracy.plan(schemeCode, query(basis, period, null, method, false));
        return cached(ApiResponse.of(PlanView.from(schemeCode, plan), meta(plan.sources())));
    }

    /**
     * Everything, before the release too, because the release is decided from it. It is here rather than in the admin
     * module so that both answers have the same shape. The rules for admin addresses protect it.
     */
    @Hidden
    @GetMapping("/admin/estimation-accuracy")
    ResponseEntity<ApiResponse<OperatorView>> overviewForOperators(
            @RequestParam(defaultValue = "LAST_INTRADAY") EstimateBasis basis,
            @RequestParam(defaultValue = "1Y") String period,
            @RequestParam(required = false) @Pattern(regexp = CATEGORY, message = "must be a category code") String category,
            @RequestParam(required = false) @Pattern(regexp = METHOD, message = "must be a method version") String method) {
        Overview overview = accuracy.overview(query(basis, period, category, method, true));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.of(
                new OperatorView(ReleaseCheckView.from(overview), OverviewView.from(overview)),
                meta(overview.sources())));
    }

    private static Query query(
            EstimateBasis basis, String period, String category, String method, boolean forOperator) {
        AccuracyPeriod length = Arrays.stream(AccuracyPeriod.values()).filter(value -> value.code().equals(period))
                .findFirst().orElseThrow(() -> new InvalidInputException("period", "must be one of 1M, 3M, 6M, 1Y"));
        return new Query(basis, length, category, method, forOperator);
    }

    private static Meta meta(List<DataProvider> sources) {
        Meta meta = SourceCredits.meta(sources);
        return new Meta(meta.demo(), meta.sources(), DISCLAIMER);
    }

    /** One minute, so that results disappear quickly when a right or the release is withdrawn. */
    private static <T> ResponseEntity<T> cached(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(1)).cachePublic()).body(body);
    }

    private static String percent(BigDecimal fraction) {
        return percent(fraction, RoundingMode.HALF_EVEN);
    }

    private static String percent(BigDecimal fraction, RoundingMode rounding) {
        return fraction == null ? null : fraction.movePointRight(2).setScale(4, rounding).toPlainString();
    }

    /** At least 4 decimals, and more only when the official NAV has more. */
    private static String rupees(BigDecimal value) {
        BigDecimal exact = value.stripTrailingZeros();
        return (exact.scale() < 4 ? exact.setScale(4, RoundingMode.UNNECESSARY) : exact).toPlainString();
    }

    /**
     * @param accuracyVersion  version of the comparison
     * @param estimateVersions to choose from. Their results are never combined
     * @param from             first day that could count, not the first day with a result
     */
    record ScopeView(String estimateVersion, String accuracyVersion, List<String> estimateVersions, EstimateBasis basis,
            String period, LocalDate from, LocalDate to) {

        static ScopeView from(Scope scope) {
            return new ScopeView(scope.method(), NavComparison.VERSION, scope.methods(), scope.basis(),
                    scope.period().code(), scope.from(), scope.to());
        }
    }

    record OverviewView(ScopeView scope, Unavailable unavailableReason, SummaryView summary, List<GroupView> groups,
            List<DayView> days, List<ExclusionView> exclusions, List<CategoryView> categories) {

        static OverviewView from(Overview overview) {
            AccuracyFigures figures = overview.figures();
            return new OverviewView(ScopeView.from(overview.scope()), overview.unavailable(),
                    SummaryView.from(figures.total()), GroupView.from(figures), DayView.from(figures),
                    ExclusionView.from(figures),
                    overview.categories().stream().map(one -> new CategoryView(one.code(), one.name())).toList());
        }
    }

    /**
     * @param comparisons  funds times days
     * @param excluded     funds times days without a comparison
     * @param requiredDays trading days that statistics needs. With fewer it is null
     */
    record SummaryView(int comparisons, int days, int funds, int excluded, int requiredDays, StatisticsView statistics) {

        static SummaryView from(Summary summary) {
            return new SummaryView(summary.comparisons(), summary.days(), summary.funds(), summary.excluded(),
                    AccuracyStatistics.MINIMUM_DAYS, StatisticsView.from(summary.statistics()));
        }
    }

    /**
     * @param absoluteError             size of the errors, without their sign
     * @param noChangeError             the same for a forecast that no NAV moves
     * @param averageSignedErrorPercent above zero when the estimates were too high on average
     * @param closerThanNoChangePercent share of the comparisons in which the estimate was closer than that forecast
     * @param averagePortfolioAgeDays   with 1 decimal
     */
    record StatisticsView(ErrorView absoluteError, ErrorView noChangeError, String averageSignedErrorPercent,
            String closerThanNoChangePercent, String averageCoveragePercent, String averagePortfolioAgeDays) {

        static StatisticsView from(AccuracyStatistics statistics) {
            return statistics == null ? null : new StatisticsView(ErrorView.from(statistics.error()),
                    ErrorView.from(statistics.noChange()), percent(statistics.averageSignedError()),
                    percent(statistics.closerThanNoChange()),
                    percent(statistics.averageCoverage(), RoundingMode.DOWN),
                    statistics.averagePortfolioAgeDays().setScale(1, RoundingMode.HALF_EVEN).toPlainString());
        }
    }

    record ErrorView(String medianPercent, String meanPercent, String percentile95Percent, String largestPercent) {

        static ErrorView from(ErrorSize size) {
            return new ErrorView(percent(size.median()), percent(size.mean()), percent(size.percentile95()),
                    percent(size.largest()));
        }
    }

    record GroupView(GroupName group, SummaryView summary) {

        static List<GroupView> from(AccuracyFigures figures) {
            return figures.groups().stream()
                    .map(group -> new GroupView(group.name(), SummaryView.from(group.summary()))).toList();
        }
    }

    /** @param medianAbsoluteErrorPercent null when every fund was excluded on the day, like the other median */
    record DayView(LocalDate date, int compared, int excluded, String medianAbsoluteErrorPercent,
            String medianNoChangeErrorPercent) {

        static List<DayView> from(AccuracyFigures figures) {
            return figures.days().stream().map(DayView::from).toList();
        }

        private static DayView from(Day day) {
            return new DayView(day.day(), day.compared(), day.excluded(), percent(day.medianError()),
                    percent(day.medianNoChange()));
        }
    }

    record ExclusionView(Exclusion reason, int count) {

        static List<ExclusionView> from(AccuracyFigures figures) {
            return figures.exclusions().entrySet().stream()
                    .map(entry -> new ExclusionView(entry.getKey(), entry.getValue())).toList();
        }
    }

    record CategoryView(String code, String name) {
    }

    record FundView(String schemeCode, String fundName, String amcName, SummaryView summary) {

        static FundView from(FundFigures figures) {
            PlanDescription plan = figures.plan();
            return new FundView(plan.profile().schemeCode(), plan.name(), plan.amcName(),
                    SummaryView.from(figures.summary()));
        }
    }

    /** @param results newest first */
    record PlanView(String schemeCode, ScopeView scope, Unavailable unavailableReason, SummaryView summary,
            List<GroupView> groups, List<ExclusionView> exclusions, List<ResultView> results) {

        static PlanView from(String schemeCode, PlanAccuracy accuracy) {
            AccuracyFigures figures = accuracy.figures();
            return new PlanView(schemeCode, ScopeView.from(accuracy.scope()), accuracy.unavailable(),
                    SummaryView.from(figures.total()), GroupView.from(figures), ExclusionView.from(figures),
                    accuracy.results().stream().map(ResultView::from).toList());
        }
    }

    /**
     * @param exclusionReason null when there is a comparison. With a reason, comparison is null
     * @param withheldReason  why the estimate was withheld, with ESTIMATE_WITHHELD
     * @param valuationAt     the newest price time in the estimate, or null without one
     */
    record ResultView(LocalDate date, Exclusion exclusionReason, String withheldReason, Instant valuationAt,
            ComparisonView comparison) {

        static ResultView from(AccuracyResult result) {
            FinishedEstimate estimate = result.estimate();
            return new ResultView(result.day(), result.exclusion(),
                    result.exclusion() == Exclusion.ESTIMATE_WITHHELD ? estimate.withheldReason() : null,
                    estimate == null ? null : estimate.valuationTime(),
                    result.comparison() == null ? null : ComparisonView.from(result));
        }
    }

    /**
     * Rupees per unit and percent, with 4 decimals. An error above zero means that the estimate was too high.
     *
     * @param officialNav            of the day, as published
     * @param baseNav                official NAV of the trading day before, which the estimate starts from
     * @param estimatedChangePercent since the base, like officialChangePercent
     * @param absoluteError          signedError without its sign
     * @param errorPercent           signedError as a share of the official NAV
     * @param noChangeErrorPercent   the same for a forecast that the NAV stays at the base
     * @param coveragePercent        rounded down
     */
    record ComparisonView(String indicativeNav, String officialNav, String baseNav, LocalDate baseNavDate,
            String estimatedChangePercent, String officialChangePercent, String signedError, String absoluteError,
            String errorPercent, String noChangeErrorPercent, String coveragePercent, String weightBasis,
            LocalDate portfolioDate, int portfolioAgeDays) {

        static ComparisonView from(AccuracyResult result) {
            NavComparison comparison = result.comparison();
            FinishedEstimate estimate = result.estimate();
            return new ComparisonView(rupees(comparison.indicativeNav()), rupees(result.official().value()),
                    rupees(result.base().value()), result.baseNavDate(), percent(estimate.movement()),
                    percent(comparison.officialChange()), rupees(comparison.signedError()),
                    rupees(comparison.signedError().abs()), percent(comparison.percentageError()),
                    percent(comparison.noChangeError()), percent(estimate.coverage(), RoundingMode.DOWN),
                    estimate.weightBasis(), estimate.disclosedOn(), result.portfolioAgeDays());
        }
    }

    record OperatorView(ReleaseCheckView releaseCheck, OverviewView accuracy) {
    }

    /**
     * The measurable part of section 6.3 in docs/PRODUCT_REQUIREMENTS.md. It decides nothing by itself.
     *
     * @param medianBeatsNoChange null without statistics
     */
    record ReleaseCheckView(boolean released, int days, int requiredDays, boolean enoughDays,
            Boolean medianBeatsNoChange) {

        private static final int REQUIRED_DAYS = 60;

        static ReleaseCheckView from(Overview overview) {
            Summary total = overview.figures().total();
            AccuracyStatistics statistics = total.statistics();
            return new ReleaseCheckView(overview.released(), total.days(), REQUIRED_DAYS,
                    total.days() >= REQUIRED_DAYS, statistics == null ? null
                    : statistics.error().median().compareTo(statistics.noChange().median()) < 0);
        }
    }
}
