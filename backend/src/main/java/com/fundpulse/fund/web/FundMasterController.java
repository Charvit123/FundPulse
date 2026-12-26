package com.fundpulse.fund.web;

import com.fundpulse.fund.domain.FundMasterService;
import com.fundpulse.fund.domain.FundMasterService.AmcSummary;
import com.fundpulse.fund.domain.FundMasterService.Fund;
import com.fundpulse.fund.domain.FundMasterService.FundPage;
import com.fundpulse.fund.domain.FundMasterService.Sourced;
import com.fundpulse.fund.domain.FundSearch;
import com.fundpulse.fund.domain.OptionType;
import com.fundpulse.fund.domain.PlanType;
import com.fundpulse.fund.domain.SchemeStatus;
import com.fundpulse.fund.domain.SchemeStructure;
import com.fundpulse.fund.persistence.FundCategory;
import com.fundpulse.fund.persistence.SchemePlan;
import com.fundpulse.shared.api.ApiResponse;
import com.fundpulse.shared.api.ApiResponse.Meta;
import com.fundpulse.shared.api.ApiResponse.Source;
import com.fundpulse.shared.api.PageInfo;
import com.fundpulse.sourcing.api.DataProvider;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.time.LocalDate;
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
@Tag(name = "Funds", description = "Fund houses, categories and schemes with their plans and options")
class FundMasterController {

    private static final String CODE = "[a-z0-9-]{1,60}";
    private static final String CODE_MESSAGE = "must be a code of lower-case letters, digits and hyphens";

    private final FundMasterService service;

    FundMasterController(FundMasterService service) {
        this.service = service;
    }

    @GetMapping("/funds")
    @Operation(summary = "Search, filter and sort funds",
            description = "One entry per scheme, with the plans that fit the search. q matches when all its words are "
                    + "in the fund or AMC name, or when it is a scheme code or ISIN. Several values of amc or category "
                    + "widen the result. Funds without a category are last when sorting by it.")
    ResponseEntity<ApiResponse<List<FundView>>> funds(
            @RequestParam(defaultValue = "") @Size(max = 100)
            @Pattern(regexp = "\\P{Cntrl}*", message = "must not contain control characters") String q,
            @RequestParam(defaultValue = "") @Size(max = 50)
            List<@Pattern(regexp = CODE, message = CODE_MESSAGE) String> amc,
            @RequestParam(defaultValue = "") @Size(max = 50)
            List<@Pattern(regexp = CODE, message = CODE_MESSAGE) String> category,
            @RequestParam(required = false) PlanType plan,
            @RequestParam(required = false) OptionType option,
            @RequestParam(required = false) SchemeStatus status,
            @RequestParam(defaultValue = "NAME") FundSearch.Sort sort,
            @RequestParam(defaultValue = "ASC") FundSearch.Direction direction,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int size) {
        FundPage result = service.search(new FundSearch(q.isBlank() ? null : q.strip(), amc, category, plan, option,
                status, sort, direction, page, size));
        return cached(ApiResponse.page(result.funds().stream().map(FundView::from).toList(),
                new PageInfo(page, size, result.total()), meta(result.sources())));
    }

    @GetMapping("/funds/{schemeCode}")
    @Operation(summary = "The fund that a scheme code belongs to, with all its plans and options")
    ResponseEntity<ApiResponse<FundView>> fund(
            @PathVariable @Pattern(regexp = "[A-Z0-9-]{1,20}", message = "must be a scheme code") String schemeCode) {
        Sourced<Fund> fund = service.fund(schemeCode);
        return cached(ApiResponse.of(FundView.from(fund.data()), meta(fund.sources())));
    }

    @GetMapping("/amcs")
    @Operation(summary = "All fund houses (AMCs) by name, with their number of schemes")
    ResponseEntity<ApiResponse<List<AmcView>>> amcs() {
        Sourced<List<AmcSummary>> amcs = service.amcs();
        return cached(ApiResponse.of(amcs.data().stream().map(AmcView::from).toList(), meta(amcs.sources())));
    }

    @GetMapping("/amcs/{code}")
    @Operation(summary = "One fund house")
    ResponseEntity<ApiResponse<AmcView>> amc(
            @PathVariable @Pattern(regexp = CODE, message = CODE_MESSAGE) String code) {
        Sourced<AmcSummary> amc = service.amc(code);
        return cached(ApiResponse.of(AmcView.from(amc.data()), meta(amc.sources())));
    }

    @GetMapping("/fund-categories")
    @Operation(summary = "All fund categories, by group and name",
            description = "validTo is set for a category that is no longer used for new classifications.")
    ResponseEntity<ApiResponse<List<CategoryView>>> categories() {
        Sourced<List<FundCategory>> categories = service.categories();
        return cached(ApiResponse.of(categories.data().stream().map(CategoryView::from).toList(),
                meta(categories.sources())));
    }

    /** One minute, so that data disappears quickly when a source's rights end. */
    private static <T> ResponseEntity<T> cached(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(1)).cachePublic()).body(body);
    }

    private static Meta meta(List<DataProvider> sources) {
        return new Meta(
                sources.stream().anyMatch(DataProvider::synthetic),
                sources.stream().map(source -> new Source(source.name(), source.attribution(),
                        source.declaredDelay() == null ? null : source.declaredDelay().toMinutes())).toList(),
                null);
    }

    record CodeAndName(String code, String name) {
    }

    /**
     * @param status     null when no source states it
     * @param sourceAsOf date of the edition of the source that the scheme was read from
     */
    record FundView(
            String name,
            CodeAndName amc,
            CategoryView category,
            String benchmark,
            SchemeStructure structure,
            SchemeStatus status,
            LocalDate statusAsOf,
            String mergedInto,
            LocalDate launchDate,
            LocalDate sourceAsOf,
            List<PlanView> plans) {

        static FundView from(Fund fund) {
            var scheme = fund.scheme();
            return new FundView(
                    scheme.getName(),
                    new CodeAndName(scheme.getAmc().getCode(), scheme.getAmc().getName()),
                    scheme.getCategory() == null ? null : CategoryView.from(scheme.getCategory()),
                    fund.benchmark() == null ? null : fund.benchmark().getName(),
                    scheme.getStructure(),
                    scheme.getStatus(),
                    scheme.getStatusAsOf(),
                    fund.mergedInto() == null ? null : fund.mergedInto().getName(),
                    scheme.getLaunchDate(),
                    scheme.getSourceAsOf(),
                    fund.plans().stream().map(PlanView::from).toList());
        }
    }

    /**
     * @param plan       null when the source does not say
     * @param option     null when the source's text does not fit a known option
     * @param planText   the source's own words
     * @param optionText the source's own words, such as "Monthly IDCW"
     */
    record PlanView(
            String schemeCode,
            PlanType plan,
            OptionType option,
            String planText,
            String optionText,
            String isin,
            String isinReinvestment) {

        static PlanView from(SchemePlan plan) {
            return new PlanView(plan.getSchemeCode(), plan.getPlanType(), plan.getOptionType(),
                    plan.getSourcePlan(), plan.getSourceOption(), plan.getIsin(), plan.getIsinReinvestment());
        }
    }

    record CategoryView(String code, String group, String name, LocalDate validFrom, LocalDate validTo) {

        static CategoryView from(FundCategory category) {
            return new CategoryView(category.getCode(), category.getGroupName(), category.getName(),
                    category.getValidFrom(), category.getValidTo());
        }
    }

    record AmcView(String code, String name, String websiteUrl, long schemeCount) {

        static AmcView from(AmcSummary summary) {
            return new AmcView(summary.amc().getCode(), summary.amc().getName(), summary.amc().getWebsiteUrl(),
                    summary.schemes());
        }
    }
}
