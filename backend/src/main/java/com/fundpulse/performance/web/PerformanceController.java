package com.fundpulse.performance.web;

import com.fundpulse.officialnav.api.NavPoint;
import com.fundpulse.performance.api.FundReturns;
import com.fundpulse.performance.api.Unavailable;
import com.fundpulse.performance.domain.PerformanceService;
import com.fundpulse.performance.domain.PerformanceService.Daily;
import com.fundpulse.performance.domain.PerformanceService.DailyReturn;
import com.fundpulse.performance.domain.PerformanceService.PlanReturns;
import com.fundpulse.performance.domain.PerformanceService.Returns;
import com.fundpulse.performance.domain.PerformanceService.Rolling;
import com.fundpulse.performance.domain.PerformanceService.Warning;
import com.fundpulse.performance.domain.PeriodReturn;
import com.fundpulse.performance.domain.RollingReturns;
import com.fundpulse.performance.domain.RollingReturns.Window;
import com.fundpulse.shared.api.ApiResponse;
import com.fundpulse.shared.api.ApiResponse.Meta;
import com.fundpulse.shared.api.InvalidInputException;
import com.fundpulse.shared.api.PageInfo;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.SourceCredits;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/funds")
@Tag(name = "Historical performance",
        description = "Returns from official NAVs only. Past performance may or may not be sustained in future.")
class PerformanceController {

    /** Changes when a formula or rule in docs/FINANCIAL_CALCULATIONS.md changes a published figure. */
    private static final String METHODOLOGY = FundReturns.METHODOLOGY;
    private static final String DISCLAIMER = "PAST_PERFORMANCE";
    private static final String CODE = "[A-Z0-9-]{1,20}";
    private static final String CODE_MESSAGE = "must be a scheme code";

    private final PerformanceService service;

    PerformanceController(PerformanceService service) {
        this.service = service;
    }

    @GetMapping("/{schemeCode}/performance")
    @Operation(summary = "Returns of one plan up to its latest NAV",
            description = "Percentages with 4 decimals. A period without a return says why. Benchmark returns are not "
                    + "available, because no index data is licensed.")
    ResponseEntity<ApiResponse<PerformanceView>> performance(
            @PathVariable @Pattern(regexp = CODE, message = CODE_MESSAGE) String schemeCode) {
        Returns returns = service.ofPlan(schemeCode);
        PlanReturns plan = returns.plans().getFirst();
        return cached(ApiResponse.of(new PerformanceView(schemeCode, METHODOLOGY, plan.firstNavDate(),
                plan.unavailable() == null ? returns.endDate() : null, plan.unavailable(), views(plan),
                BenchmarkView.NONE), meta(returns.sources())));
    }

    @GetMapping("/performance")
    @Operation(summary = "Returns of several plans up to one common end date",
            description = "In the order of the request. warnings says why the returns are not like-for-like.")
    ResponseEntity<ApiResponse<ComparedView>> performanceOfSeveral(
            @RequestParam @Size(min = 1, max = 100)
            List<@Pattern(regexp = CODE, message = CODE_MESSAGE) String> schemeCodes) {
        Returns returns = service.ofPlans(schemeCodes);
        return cached(ApiResponse.of(new ComparedView(METHODOLOGY, returns.endDate(), returns.warnings(),
                returns.plans().stream().map(plan -> new PlanView(plan.plan().schemeCode(), plan.firstNavDate(),
                        plan.unavailable(), views(plan))).toList()), meta(returns.sources())));
    }

    @GetMapping("/{schemeCode}/performance/rolling")
    @Operation(summary = "The return of every 1, 3 or 5-year period of one plan, oldest first",
            description = "One period ends on each day with a NAV. Returns over 3 and 5 years are per year.")
    ResponseEntity<ApiResponse<RollingView>> rolling(
            @PathVariable @Pattern(regexp = CODE, message = CODE_MESSAGE) String schemeCode,
            @Parameter(schema = @Schema(allowableValues = {"1Y", "3Y", "5Y"}))
            @RequestParam(defaultValue = "1Y") String window) {
        Window length = Arrays.stream(Window.values()).filter(value -> value.code().equals(window)).findFirst()
                .orElseThrow(() -> new InvalidInputException("window", "must be one of 1Y, 3Y, 5Y"));
        Rolling rolling = service.rolling(schemeCode, length);
        return cached(ApiResponse.of(RollingView.from(schemeCode, length, rolling), meta(rolling.sources())));
    }

    @GetMapping("/{schemeCode}/performance/daily")
    @Operation(summary = "Each NAV of one plan with its change from the NAV before it, newest first")
    ResponseEntity<ApiResponse<List<DailyView>>> daily(
            @PathVariable @Pattern(regexp = CODE, message = CODE_MESSAGE) String schemeCode,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int size) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new InvalidInputException("from", "must not be after to");
        }
        Daily daily = service.daily(schemeCode, from, to, page, size);
        return cached(ApiResponse.page(daily.days().stream().map(DailyView::from).toList(),
                new PageInfo(page, size, daily.total()), meta(daily.sources())));
    }

    private static List<PeriodView> views(PlanReturns plan) {
        return plan.periods().stream().map(PeriodView::from).toList();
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

    /**
     * @param firstNavDate the first NAV that FundPulse has, which can be later than the fund's launch
     * @param periods      empty when unavailableReason applies to the whole plan
     */
    record PerformanceView(String schemeCode, String methodologyVersion, LocalDate firstNavDate, LocalDate endDate,
            Unavailable unavailableReason, List<PeriodView> periods, BenchmarkView benchmark) {
    }

    record BenchmarkView(boolean available, String unavailableReason) {
        static final BenchmarkView NONE = new BenchmarkView(false, "INDEX_DATA_NOT_LICENSED");
    }

    record ComparedView(
            String methodologyVersion, LocalDate endDate, Set<Warning> warnings, List<PlanView> plans) {
    }

    record PlanView(
            String schemeCode, LocalDate firstNavDate, Unavailable unavailableReason, List<PeriodView> periods) {
    }

    /**
     * @param targetStartDate         the day on which the period should start
     * @param startNav                the NAV that was used, exactly as published
     * @param returnPercent           over the whole period
     * @param annualisedReturnPercent CAGR. Null for periods up to one year
     */
    record PeriodView(String period, LocalDate targetStartDate, NavView startNav, NavView endNav, Long days,
            String returnPercent, String annualisedReturnPercent, boolean includesLargeNavChange,
            Unavailable unavailableReason) {

        static PeriodView from(PeriodReturn result) {
            return new PeriodView(result.period().code(), result.targetStart(), NavView.from(result.start()),
                    NavView.from(result.end()), result.start() == null ? null : result.days(),
                    text(result.percent()), text(result.annualised()), result.largeChange(), result.unavailable());
        }
    }

    record NavView(LocalDate navDate, String value) {

        static NavView from(NavPoint nav) {
            return nav == null ? null : new NavView(nav.date(), nav.published());
        }
    }

    /** @param annualised whether the percentages are per year */
    record RollingView(String schemeCode, String methodologyVersion, String window, boolean annualised,
            Unavailable unavailableReason, int count, int skipped, String minimumPercent, String medianPercent,
            String maximumPercent, List<LocalDate> largeNavChanges, List<RollingPointView> returns) {

        static RollingView from(String schemeCode, Window window, Rolling rolling) {
            RollingReturns returns = rolling.returns() != null ? rolling.returns()
                    : new RollingReturns(List.of(), 0, null, null, null);
            return new RollingView(schemeCode, METHODOLOGY, window.code(), window.isAnnualised(),
                    rolling.unavailable(), returns.points().size(), returns.skipped(), text(returns.minimum()),
                    text(returns.median()), text(returns.maximum()), rolling.largeChanges(),
                    returns.points().stream().map(point -> new RollingPointView(
                            point.start(), point.end(), text(point.percent()))).toList());
        }
    }

    record RollingPointView(LocalDate startDate, LocalDate endDate, String returnPercent) {
    }

    /** @param previousNavDate the day that the change is measured from, or null without a return */
    record DailyView(LocalDate navDate, String value, LocalDate previousNavDate, String returnPercent,
            boolean largeNavChange, Unavailable unavailableReason) {

        static DailyView from(DailyReturn day) {
            PeriodReturn change = day.change();
            return new DailyView(day.nav().date(), day.nav().published(),
                    change.start() == null ? null : change.start().date(), text(change.percent()),
                    change.largeChange(), change.unavailable());
        }
    }
}
