package com.fundpulse.sector.web;

import com.fundpulse.fund.api.FundCatalog.PlanDescription;
import com.fundpulse.fund.api.OptionType;
import com.fundpulse.fund.api.PlanType;
import com.fundpulse.holdings.api.Change;
import com.fundpulse.holdings.api.DisclosedPortfolios.Missing;
import com.fundpulse.holdings.api.IndustryChanges.IndustryChange;
import com.fundpulse.sector.domain.SectorProfile;
import com.fundpulse.sector.domain.SectorProfile.Concentration;
import com.fundpulse.sector.domain.SectorProfile.NoConcentration;
import com.fundpulse.sector.domain.SectorService;
import com.fundpulse.sector.domain.SectorService.SectorComparison;
import com.fundpulse.sector.domain.SectorService.SectorFund;
import com.fundpulse.sector.domain.SectorService.SectorRow;
import com.fundpulse.sector.domain.SectorService.Sectors;
import com.fundpulse.sector.domain.SectorService.Warning;
import com.fundpulse.shared.api.ApiResponse;
import com.fundpulse.sourcing.api.SourceCredits;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/funds")
@Tag(name = "Sectors", description = "Sectors of the shares in disclosed portfolios, in each fund house's own words.")
class SectorController {

    private static final String CODE = "[A-Z0-9-]{1,20}";
    private static final String CODE_MESSAGE = "must be a scheme code";

    private final SectorService service;

    SectorController(SectorService service) {
        this.service = service;
    }

    @GetMapping("/{schemeCode}/sectors")
    @Operation(summary = "Sectors of a fund's latest portfolio, with their change since the one before",
            description = "Weights are percent of net assets, as disclosed. Changes are differences between two dated "
                    + "files, not trades. Concentration is left out when too few shares have a sector.")
    ResponseEntity<ApiResponse<SectorsView>> sectors(
            @PathVariable @Pattern(regexp = CODE, message = CODE_MESSAGE) String schemeCode) {
        Sectors sectors = service.ofPlan(schemeCode);
        return cached(ApiResponse.of(SectorsView.from(sectors), SourceCredits.meta(sectors.sources())));
    }

    @GetMapping("/sectors")
    @Operation(summary = "Sector weights of two to five plans side by side",
            description = "In the order of the request. Sectors are matched by name only, and warnings says when that is "
                    + "uncertain. Unknown codes are listed. 404 when no code is known.")
    ResponseEntity<ApiResponse<SectorComparisonView>> compare(
            @RequestParam @Size(min = 2, max = 5, message = "must have 2 to 5 scheme codes")
            List<@Pattern(regexp = CODE, message = CODE_MESSAGE) String> schemeCodes) {
        SectorComparison comparison = service.compare(schemeCodes);
        return cached(ApiResponse.of(SectorComparisonView.from(comparison), SourceCredits.meta(comparison.sources())));
    }

    /** One minute, so that data disappears quickly when a source's rights end. */
    private static <T> ResponseEntity<T> cached(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(1)).cachePublic()).body(body);
    }

    private static String percent(BigDecimal fraction) {
        return fraction == null ? null
                : fraction.movePointRight(2).setScale(4, RoundingMode.HALF_EVEN).toPlainString();
    }

    /**
     * @param earlierAsOfDate the portfolio before, or null when there is none. Then sectors have no change
     * @param sectors         largest first, including those that only the earlier portfolio names
     */
    record SectorsView(String schemeCode, String methodologyVersion, SectorPortfolioView portfolio,
            LocalDate earlierAsOfDate, List<SectorView> sectors) {

        static SectorsView from(Sectors sectors) {
            SectorFund fund = sectors.fund();
            List<SectorView> rows = sectors.changes().earlier() != null
                    ? sectors.changes().industries().stream().map(SectorView::from).toList()
                    : fund.profile() == null ? List.of() : fund.profile().sectors().stream().map(sector ->
                            new SectorView(sector.name(), percent(sector.weight()), null, null, null)).toList();
            return new SectorsView(fund.plan().profile().schemeCode(), SectorProfile.METHODOLOGY,
                    SectorPortfolioView.from(fund), sectors.changes().earlier(), rows);
        }
    }

    /**
     * @param name             null for shares whose sector is not given
     * @param weightPercent    null when the latest portfolio does not name the sector, or gives no weight for it
     * @param change           null without an earlier portfolio
     * @param differencePoints percentage points of net assets, or null unless both weights are known
     */
    record SectorView(String name, String weightPercent, String earlierWeightPercent, Change change,
            String differencePoints) {

        static SectorView from(IndustryChange sector) {
            return new SectorView(sector.name(), percent(sector.laterWeight()), percent(sector.earlierWeight()),
                    sector.change(), percent(sector.difference()));
        }
    }

    /**
     * Everything but the reason is null when there is no portfolio.
     *
     * @param sharesPercent       weight of all Indian and foreign shares
     * @param unnamedPercent      weight of the shares without a sector
     * @param sharesWithoutWeight lines that no percentage includes
     * @param concentration       null when concentrationUnavailableReason says why
     */
    record SectorPortfolioView(LocalDate asOfDate, Long ageDays, Boolean overdue, Missing unavailableReason,
            String sharesPercent, String unnamedPercent, Long sharesWithoutWeight, ConcentrationView concentration,
            NoConcentration concentrationUnavailableReason) {

        static SectorPortfolioView from(SectorFund fund) {
            SectorProfile profile = fund.profile();
            if (profile == null) {
                return new SectorPortfolioView(null, null, null, fund.missing(), null, null, null, null, null);
            }
            return new SectorPortfolioView(fund.asOf(), fund.ageDays(), fund.overdue(), null,
                    percent(profile.shares()), percent(profile.unnamed()), profile.sharesWithoutWeight(),
                    ConcentrationView.from(profile.concentration()), profile.unavailable());
        }
    }

    /** @param sectors number of sectors with a name */
    record ConcentrationView(int sectors, String largestName, String largestPercent, String topThreePercent) {

        static ConcentrationView from(Concentration concentration) {
            return concentration == null ? null : new ConcentrationView(concentration.sectors(),
                    concentration.largestName(), percent(concentration.largest()), percent(concentration.topThree()));
        }
    }

    /** @param unknownSchemeCodes codes that do not exist or may not be shown */
    record SectorComparisonView(String methodologyVersion, Set<Warning> warnings, List<String> unknownSchemeCodes,
            List<SectorFundView> funds, List<SectorRowView> sectors) {

        static SectorComparisonView from(SectorComparison comparison) {
            return new SectorComparisonView(SectorProfile.METHODOLOGY, comparison.warnings(),
                    comparison.unknownCodes(), comparison.funds().stream().map(SectorFundView::from).toList(),
                    comparison.sectors().stream().map(SectorRowView::from).toList());
        }
    }

    /** @param ended whether a source says that the fund was closed or merged */
    record SectorFundView(String schemeCode, String name, String amcName, String categoryName, PlanType plan,
            OptionType option, String planText, String optionText, boolean ended, SectorPortfolioView portfolio) {

        static SectorFundView from(SectorFund fund) {
            PlanDescription plan = fund.plan();
            return new SectorFundView(plan.profile().schemeCode(), plan.name(), plan.amcName(),
                    plan.category() == null ? null : plan.category().name(), plan.profile().plan(),
                    plan.profile().option(), plan.planText(), plan.optionText(), plan.ended(),
                    SectorPortfolioView.from(fund));
        }
    }

    /**
     * @param weightPercents one for each fund, in the order of the funds. Null when its portfolio does not name the
     *                       sector, which does not mean 0%
     * @param spreadPoints   largest minus smallest, or null unless every portfolio names the sector
     */
    record SectorRowView(String name, List<String> weightPercents, String spreadPoints) {

        static SectorRowView from(SectorRow row) {
            return new SectorRowView(row.name(), row.weights().stream().map(SectorController::percent).toList(),
                    percent(row.spread()));
        }
    }
}
