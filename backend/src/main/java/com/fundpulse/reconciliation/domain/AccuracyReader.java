package com.fundpulse.reconciliation.domain;

import com.fundpulse.fund.api.FundCatalog;
import com.fundpulse.fund.api.FundCatalog.Category;
import com.fundpulse.fund.api.FundCatalog.PlanDescription;
import com.fundpulse.fund.api.OptionType;
import com.fundpulse.fund.api.PlanProfile;
import com.fundpulse.fund.api.SchemePlans;
import com.fundpulse.inav.api.FinishedEstimates;
import com.fundpulse.inav.api.MarketEstimates;
import com.fundpulse.reconciliation.domain.AccuracyFigures.Summary;
import com.fundpulse.reconciliation.persistence.AccuracyRepository;
import com.fundpulse.shared.api.InvalidInputException;
import com.fundpulse.shared.api.MarketTime;
import com.fundpulse.shared.api.ResourceNotFoundException;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import com.fundpulse.sourcing.api.UsageRight;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads stored comparisons. Rights, approved categories and the release are checked on every call. */
@Service
@Transactional(readOnly = true)
public class AccuracyReader {

    private final AccuracyRepository results;
    private final SchemePlans plans;
    private final FundCatalog catalog;
    private final MarketEstimates categories;
    private final FinishedEstimates estimates;
    private final DataProviders providers;
    private final Clock clock;

    AccuracyReader(AccuracyRepository results, SchemePlans plans, FundCatalog catalog, MarketEstimates categories,
            FinishedEstimates estimates, DataProviders providers, Clock clock) {
        this.results = results;
        this.plans = plans;
        this.catalog = catalog;
        this.categories = categories;
        this.estimates = estimates;
        this.providers = providers;
        this.clock = clock;
    }

    boolean isApproved(String category) {
        return categories.supportedCategories().contains(category);
    }

    /** Over all funds, each with one plan. */
    Overview overview(Query query) {
        Scope scope = scope(query);
        Set<String> approved = categories.supportedCategories();
        List<PlanProfile> growth = plans.growthPlans(approved);
        Selection selection = select(planIds(growth, query.category()), scope, query, true);
        // One plan is enough to learn the name of its category.
        List<Category> names = catalog.describe(growth.stream()
                        .collect(Collectors.toMap(PlanProfile::categoryCode, PlanProfile::schemeCode, (one, two) -> one))
                        .values()).values().stream()
                .map(PlanDescription::category).filter(Objects::nonNull)
                .sorted(Comparator.comparing(Category::name)).toList();
        return new Overview(scope, selection.unavailable(), AccuracyFigures.of(selection.results()), names,
                estimates.isReleased(scope.method()), selection.sources());
    }

    /** One line for each fund with results, sorted by name. */
    FundList funds(Query query) {
        Scope scope = scope(query);
        List<PlanProfile> growth = plans.growthPlans(categories.supportedCategories());
        Selection selection = select(planIds(growth, query.category()), scope, query, true);
        Map<Long, List<AccuracyResult>> byPlan =
                selection.results().stream().collect(Collectors.groupingBy(AccuracyResult::planId));
        Map<String, PlanDescription> described = catalog.describe(growth.stream()
                .filter(plan -> byPlan.containsKey(plan.id())).map(PlanProfile::schemeCode).toList());
        List<FundFigures> all = described.values().stream()
                .sorted(Comparator.comparing(PlanDescription::name, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(plan -> plan.profile().schemeCode()))
                .map(plan -> new FundFigures(plan, Summary.of(byPlan.get(plan.profile().id())))).toList();
        return new FundList(all, all.size(), selection.sources());
    }

    /** One plan with every day, newest first. */
    public PlanAccuracy plan(String schemeCode, Query query) {
        PlanProfile plan = plans.findVisible(List.of(schemeCode)).get(schemeCode);
        if (plan == null) {
            throw new ResourceNotFoundException("No fund with the scheme code " + schemeCode + " is available.");
        }
        Scope scope = scope(query);
        Unavailable unsuitable = unsuitable(plan);
        if (unsuitable != null) {
            return new PlanAccuracy(scope, unsuitable, AccuracyFigures.of(List.of()), List.of(), List.of());
        }
        Selection selection = select(List.of(plan.id()), scope, query, false);
        return new PlanAccuracy(scope, selection.unavailable(), AccuracyFigures.of(selection.results()),
                selection.results().reversed(), selection.sources());
    }

    private Unavailable unsuitable(PlanProfile plan) {
        if (plan.categoryCode() == null || !categories.supportedCategories().contains(plan.categoryCode())) {
            return Unavailable.CATEGORY_NOT_SUPPORTED;
        }
        return plan.option() == OptionType.GROWTH ? null
                : plan.option() == OptionType.IDCW ? Unavailable.PAYOUT_DATA_MISSING : Unavailable.OPTION_NOT_SUPPORTED;
    }

    /** @return every method to choose from */
    Set<String> requireMethod(String method) {
        Set<String> methods = new TreeSet<>(results.methods());
        methods.add(estimates.currentMethod());
        if (!methods.contains(method)) {
            throw new InvalidInputException("method", "must be one of " + String.join(", ", methods));
        }
        return methods;
    }

    private Scope scope(Query query) {
        String method = query.method() == null ? estimates.currentMethod() : query.method();
        Set<String> methods = requireMethod(method);
        LocalDate today = MarketTime.dateOf(clock.instant());
        return new Scope(method, List.copyOf(methods), query.basis(), query.period(), query.period().start(today), today);
    }

    private static List<Long> planIds(List<PlanProfile> growth, String category) {
        return growth.stream().filter(plan -> category == null || category.equals(plan.categoryCode()))
                .map(PlanProfile::id).toList();
    }

    /** Real and invented data are never mixed. Real results win as soon as there are any that may be shown. */
    private Selection select(Collection<Long> planIds, Scope scope, Query query, boolean onePerFund) {
        List<AccuracyResult> found = results
                .current(planIds, scope.method(), scope.basis(), scope.from(), scope.to(), onePerFund);
        LocalDate today = scope.to();
        Map<String, DataProvider> usable = providers.displayable().stream()
                .filter(provider -> provider.allows(UsageRight.DERIVE, today))
                .collect(Collectors.toMap(DataProvider::code, Function.identity()));
        Map<String, Boolean> synthetic = new HashMap<>();
        found.stream().flatMap(AccuracyResult::providers).distinct().forEach(code ->
                synthetic.put(code, providers.find(code).map(DataProvider::synthetic).orElse(false)));

        // A result without a comparison shows no figure of a source, so only invented ones need the check.
        Function<AccuracyResult, Origin> originOf = result -> {
            Origin origin = Origin.of(result, synthetic);
            boolean permitted = result.providers().allMatch(usable::containsKey);
            return !permitted && (result.exclusion() == null || origin == Origin.INVENTED) ? Origin.BLOCKED : origin;
        };
        Set<Origin> origins = found.stream().map(originOf).collect(Collectors.toSet());
        boolean showsReal = query.forOperator() || estimates.isReleased(scope.method());
        Origin shown = showsReal && origins.contains(Origin.REAL) ? Origin.REAL
                : origins.contains(Origin.INVENTED) ? Origin.INVENTED : null;
        if (shown == null) {
            return new Selection(origins.contains(Origin.REAL) ? Unavailable.NOT_RELEASED
                    : origins.contains(Origin.BLOCKED) ? Unavailable.NOT_PERMITTED : Unavailable.NO_RESULTS,
                    List.of(), List.of());
        }
        List<AccuracyResult> kept = found.stream()
                .filter(result -> Set.of(shown, Origin.UNKNOWN).contains(originOf.apply(result))).toList();
        return new Selection(null, kept, kept.stream().flatMap(AccuracyResult::providers).distinct().sorted()
                .map(usable::get).filter(Objects::nonNull).toList());
    }

    private enum Origin {
        REAL, INVENTED,
        /** No source was involved, because there was no estimate. */
        UNKNOWN,
        BLOCKED;

        static Origin of(AccuracyResult result, Map<String, Boolean> synthetic) {
            List<String> codes = result.providers().toList();
            return codes.stream().anyMatch(synthetic::get) ? INVENTED : result.estimate() == null ? UNKNOWN : REAL;
        }
    }

    /** Why there is nothing to show. */
    public enum Unavailable {
        CATEGORY_NOT_SUPPORTED,
        /** An IDCW option can pay out on any day, which lowers its NAV, and no source of payouts is approved. */
        PAYOUT_DATA_MISSING,
        OPTION_NOT_SUPPORTED,
        /** Nothing was compared or excluded in the period. */
        NO_RESULTS,
        NOT_PERMITTED,
        /** There are results from real data, but the method is not released. */
        NOT_RELEASED
    }

    /**
     * @param category    code, or null for all
     * @param method      version of the estimate method, or null for the current one
     * @param forOperator also shows results of a method that is not released
     */
    public record Query(EstimateBasis basis, AccuracyPeriod period, String category, String method, boolean forOperator) {
    }

    /** @param methods versions of the estimate method to choose from. Their results are never combined */
    public record Scope(String method, List<String> methods, EstimateBasis basis, AccuracyPeriod period, LocalDate from,
            LocalDate to) {
    }

    /** @param categories that have been approved for estimates */
    public record Overview(Scope scope, Unavailable unavailable, AccuracyFigures figures, List<Category> categories,
            boolean released, List<DataProvider> sources) {
    }

    public record FundFigures(PlanDescription plan, Summary summary) {
    }

    /** @param total funds on all pages */
    public record FundList(List<FundFigures> funds, int total, List<DataProvider> sources) {
    }

    /** @param results newest first */
    public record PlanAccuracy(Scope scope, Unavailable unavailable, AccuracyFigures figures,
            List<AccuracyResult> results, List<DataProvider> sources) {
    }

    private record Selection(Unavailable unavailable, List<AccuracyResult> results, List<DataProvider> sources) {
    }
}
