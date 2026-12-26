package com.fundpulse.holdings.web;

import com.fundpulse.holdings.api.AssetClass;
import com.fundpulse.holdings.api.PortfolioFigures;
import com.fundpulse.holdings.domain.Disclosure;
import com.fundpulse.holdings.domain.Holding;
import com.fundpulse.holdings.domain.PortfolioChangeService;
import com.fundpulse.holdings.domain.PortfolioChangeService.Comparison;
import com.fundpulse.holdings.domain.PortfolioChangeService.Unavailable;
import com.fundpulse.holdings.domain.PortfolioChanges;
import com.fundpulse.holdings.domain.PortfolioChanges.Change;
import com.fundpulse.holdings.domain.PortfolioChanges.GroupChange;
import com.fundpulse.holdings.domain.PortfolioChanges.HoldingChange;
import com.fundpulse.holdings.domain.PortfolioChanges.QuantityChange;
import com.fundpulse.holdings.web.HoldingsController.DisclosureView;
import com.fundpulse.marketdata.api.SecurityEvent;
import com.fundpulse.shared.api.ApiResponse;
import com.fundpulse.sourcing.api.SourceCredits;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/funds/{schemeCode}/holdings/changes")
@Tag(name = "Disclosed holdings")
class PortfolioChangesController {

    private final PortfolioChangeService service;

    PortfolioChangesController(PortfolioChangeService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "What differs between two disclosed portfolios of a fund",
            description = "These are differences between two dated files, not trades: a weight also changes when "
                    + "prices do. Without dates, the latest portfolio is compared with the one before it. "
                    + "unavailableReason "
                    + "says why there is no comparison.")
    ResponseEntity<ApiResponse<ChangesView>> changes(
            @PathVariable @Pattern(regexp = HoldingsController.CODE, message = HoldingsController.CODE_MESSAGE)
            String schemeCode,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate to) {
        Comparison comparison = service.compare(schemeCode, from, to);
        return HoldingsController.cached(ApiResponse.of(
                ChangesView.from(schemeCode, comparison), SourceCredits.meta(comparison.sources())));
    }

    /**
     * @param earlier          null when unavailableReason says why there is no comparison
     * @param later            null when there is no portfolio at all
     * @param counts           one for each kind of change, also when it is zero
     * @param earlierUnmatched lines without a valid ISIN, which cannot be followed. Cash and derivatives are only in
     *                         assetClasses
     * @param industries       of shares only, in the fund house's own words
     */
    record ChangesView(String schemeCode, String methodologyVersion, DisclosureView earlier, DisclosureView later,
            Unavailable unavailableReason, Long daysBetween, List<CountView> counts, List<HoldingChangeView> holdings,
            List<UnmatchedView> earlierUnmatched, List<UnmatchedView> laterUnmatched,
            List<GroupChangeView> assetClasses, List<GroupChangeView> industries) {

        static ChangesView from(String schemeCode, Comparison comparison) {
            Disclosure earlier = comparison.earlier();
            Disclosure later = comparison.later();
            PortfolioChanges changes = comparison.changes();
            DisclosureView laterView = later == null ? null : DisclosureView.from(later);
            if (changes == null) {
                return new ChangesView(schemeCode, PortfolioFigures.METHODOLOGY, null, laterView,
                        comparison.unavailable(), null, List.of(), List.of(), List.of(), List.of(), List.of(),
                        List.of());
            }
            return new ChangesView(schemeCode, PortfolioFigures.METHODOLOGY, DisclosureView.from(earlier), laterView,
                    null, ChronoUnit.DAYS.between(earlier.asOf(), later.asOf()),
                    Arrays.stream(Change.values()).map(kind -> new CountView(kind, (int) changes.holdings().stream()
                            .filter(change -> change.change() == kind).count())).toList(),
                    changes.holdings().stream().map(HoldingChangeView::from).toList(),
                    changes.earlierUnmatched().stream().map(UnmatchedView::from).toList(),
                    changes.laterUnmatched().stream().map(UnmatchedView::from).toList(),
                    changes.assetClasses().stream().map(GroupChangeView::from).toList(),
                    changes.industries().stream().map(GroupChangeView::from).toList());
        }
    }

    record CountView(Change change, int holdings) {
    }

    /**
     * @param earlierName          only when the earlier file has a clearly different name
     * @param differencePoints     percentage points of net assets, or null unless both weights are known
     * @param quantityChange       of the disclosed quantities, not adjusted for splits and bonus issues
     * @param events               recorded events up to the later day, such as a new ISIN
     * @param possiblySameAsIsin   on the other side, with the same company code. Not confirmed by any source
     */
    record HoldingChangeView(Change change, String isin, String name, String earlierName, AssetClass assetClass,
            String industry, String earlierWeightPercent, String laterWeightPercent, String differencePoints,
            String earlierQuantity, String laterQuantity, QuantityChange quantityChange,
            List<SecurityEventView> events, String possiblySameAsIsin) {

        static HoldingChangeView from(HoldingChange change) {
            return new HoldingChangeView(change.change(), change.isin(), change.name(), change.earlierName(),
                    change.assetClass(), change.industry(), HoldingsController.percent(change.earlierWeight()),
                    HoldingsController.percent(change.laterWeight()), HoldingsController.percent(change.difference()),
                    HoldingsController.plain(change.earlierQuantity()),
                    HoldingsController.plain(change.laterQuantity()), change.quantityChange(),
                    change.events().stream().map(SecurityEventView::from).toList(), change.possiblySameAs());
        }
    }

    /** @param successorIsin null for a delisting */
    record SecurityEventView(String isin, SecurityEvent.Kind kind, LocalDate effectiveOn, String successorIsin) {

        static SecurityEventView from(SecurityEvent event) {
            return new SecurityEventView(event.isin(), event.kind(), event.effectiveOn(), event.successorIsin());
        }
    }

    record UnmatchedView(String name, String statedIsin, AssetClass assetClass, String weightPercent) {

        static UnmatchedView from(Holding holding) {
            return new UnmatchedView(holding.name(), holding.statedIsin(), holding.assetClass(),
                    HoldingsController.percent(holding.weight()));
        }
    }

    /** @param name null for lines whose group is not known */
    record GroupChangeView(Change change, String name, String earlierWeightPercent, String laterWeightPercent,
            String differencePoints) {

        static GroupChangeView from(GroupChange change) {
            return new GroupChangeView(change.change(), change.name(),
                    HoldingsController.percent(change.earlierWeight()),
                    HoldingsController.percent(change.laterWeight()), HoldingsController.percent(change.difference()));
        }
    }
}
