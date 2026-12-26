package com.fundpulse.fund.domain;

import com.fundpulse.fund.api.OptionType;
import com.fundpulse.fund.persistence.Amc;
import com.fundpulse.fund.persistence.AmcRepository;
import com.fundpulse.fund.persistence.Benchmark;
import com.fundpulse.fund.persistence.FundCategory;
import com.fundpulse.fund.persistence.FundCategoryRepository;
import com.fundpulse.fund.persistence.Scheme;
import com.fundpulse.fund.persistence.SchemeFilters;
import com.fundpulse.fund.persistence.SchemePlan;
import com.fundpulse.fund.persistence.SchemePlanRepository;
import com.fundpulse.fund.persistence.SchemeRepository;
import com.fundpulse.fund.persistence.SchemeRepository.AmcCount;
import com.fundpulse.fund.persistence.SourcedEntity;
import com.fundpulse.shared.api.ResourceNotFoundException;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads AMCs, categories and schemes. It returns only what each source allows FundPulse to show. */
@Service
@Transactional(readOnly = true)
public class FundMasterService {

    private final DataProviders providers;
    private final AmcRepository amcs;
    private final FundCategoryRepository categories;
    private final SchemeRepository schemes;
    private final SchemePlanRepository plans;

    FundMasterService(DataProviders providers, AmcRepository amcs, FundCategoryRepository categories,
            SchemeRepository schemes, SchemePlanRepository plans) {
        this.providers = providers;
        this.amcs = amcs;
        this.categories = categories;
        this.schemes = schemes;
        this.plans = plans;
    }

    /** Each fund lists only the plans that fit the search. */
    public FundPage search(FundSearch search) {
        Map<String, DataProvider> visible = visibleProviders();
        Page<Scheme> page = schemes.findAll(SchemeFilters.matching(search, visible.keySet()),
                PageRequest.of(search.page(), search.size()));
        Map<Long, List<SchemePlan>> plansByScheme = plans
                .findVisible(page.map(Scheme::getId).getContent(), visible.keySet()).stream()
                .collect(Collectors.groupingBy(plan -> plan.getScheme().getId()));
        List<Fund> funds = page.getContent().stream()
                .map(scheme -> fund(scheme, fitting(plansByScheme.get(scheme.getId()), search), visible))
                .toList();
        return new FundPage(funds, page.getTotalElements(), sourcesOf(funds.stream().flatMap(Fund::rows), visible));
    }

    /** The scheme that a scheme code belongs to, with all its plans. */
    public Sourced<Fund> fund(String schemeCode) {
        Map<String, DataProvider> visible = visibleProviders();
        Scheme scheme = schemes.findOne(SchemeFilters.hasCode(List.of(schemeCode), visible.keySet()))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No fund with the scheme code " + schemeCode + " is available."));
        Fund fund = fund(scheme, plans.findVisible(List.of(scheme.getId()), visible.keySet()), visible);
        return new Sourced<>(fund, sourcesOf(fund.rows(), visible));
    }

    /** Each scheme code with its fund and only its own plan. Codes that may not be shown are left out. */
    public Map<String, Sourced<Fund>> funds(Collection<String> schemeCodes) {
        Map<String, DataProvider> visible = visibleProviders();
        Map<Long, Scheme> found = schemes
                .findAll(SchemeFilters.hasCode(schemeCodes, visible.keySet()), Pageable.unpaged()).stream()
                .collect(Collectors.toMap(Scheme::getId, Function.identity()));
        return plans.findVisible(found.keySet(), visible.keySet()).stream()
                .filter(plan -> schemeCodes.contains(plan.getSchemeCode()))
                .collect(Collectors.toMap(SchemePlan::getSchemeCode, plan -> {
                    Fund fund = fund(found.get(plan.getScheme().getId()), List.of(plan), visible);
                    return new Sourced<>(fund, sourcesOf(fund.rows(), visible));
                }));
    }

    /** Each fund that has not ended, by name, with one plan: Direct Growth if there is one, or else Growth. */
    public List<Sourced<Fund>> currentFunds() {
        Map<String, DataProvider> visible = visibleProviders();
        Map<Long, Scheme> found = schemes.findAll(SchemeFilters.visible(visible.keySet()), Pageable.unpaged()).stream()
                .filter(scheme -> scheme.getStatus() != SchemeStatus.CLOSED && scheme.getStatus() != SchemeStatus.MERGED)
                .collect(Collectors.toMap(Scheme::getId, Function.identity()));
        // The plans of a fund come with Direct first, and the first Growth plan is preferred.
        Map<Long, SchemePlan> chosen = plans.findVisible(found.keySet(), visible.keySet()).stream()
                .collect(Collectors.toMap(plan -> plan.getScheme().getId(), Function.identity(),
                        (one, other) -> isGrowth(other) && !isGrowth(one) ? other : one));
        return found.values().stream()
                .sorted(Comparator.comparing(Scheme::getName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Scheme::getId))
                .map(scheme -> fund(scheme, List.of(chosen.get(scheme.getId())), visible))
                .map(fund -> new Sourced<>(fund, sourcesOf(fund.rows(), visible)))
                .toList();
    }

    private static boolean isGrowth(SchemePlan plan) {
        return plan.getOptionType() == OptionType.GROWTH;
    }

    public Sourced<List<AmcSummary>> amcs() {
        Map<String, DataProvider> visible = visibleProviders();
        Map<Long, Long> counts = schemeCounts(visible.keySet());
        List<Amc> found = amcs.findVisible(visible.keySet());
        return new Sourced<>(
                found.stream().map(amc -> new AmcSummary(amc, counts.getOrDefault(amc.getId(), 0L))).toList(),
                sourcesOf(found.stream().map(Amc::getProviderCode), visible));
    }

    public Sourced<AmcSummary> amc(String code) {
        Map<String, DataProvider> visible = visibleProviders();
        Amc amc = amcs.findByCodeAndProviderCodeIn(code, visible.keySet())
                .orElseThrow(() -> new ResourceNotFoundException("No AMC with the code " + code + " is available."));
        return new Sourced<>(
                new AmcSummary(amc, schemeCounts(visible.keySet()).getOrDefault(amc.getId(), 0L)),
                sourcesOf(Stream.of(amc.getProviderCode()), visible));
    }

    public Sourced<List<FundCategory>> categories() {
        Map<String, DataProvider> visible = visibleProviders();
        List<FundCategory> found = categories.findVisible(visible.keySet());
        return new Sourced<>(found, sourcesOf(found.stream().map(FundCategory::getProviderCode), visible));
    }

    private Map<String, DataProvider> visibleProviders() {
        return providers.displayable().stream().collect(Collectors.toMap(DataProvider::code, Function.identity()));
    }

    private Map<Long, Long> schemeCounts(Set<String> visible) {
        return schemes.countByAmc(visible).stream().collect(Collectors.toMap(AmcCount::getAmcId, AmcCount::getSchemes));
    }

    private static List<SchemePlan> fitting(List<SchemePlan> plans, FundSearch search) {
        List<SchemePlan> fitting = plans.stream()
                .filter(plan -> search.plan() == null || plan.getPlanType() == search.plan())
                .filter(plan -> search.option() == null || plan.getOptionType() == search.option())
                .toList();
        if (search.text() == null) {
            return fitting;
        }
        // A search for one code or ISIN is about that plan, not about its neighbours.
        List<SchemePlan> identified = fitting.stream().filter(plan -> plan.isIdentifiedBy(search.text())).toList();
        return identified.isEmpty() ? fitting : identified;
    }

    /** Leaves out the benchmark and the successor when their own source may not be shown. */
    private static Fund fund(Scheme scheme, List<SchemePlan> plans, Map<String, DataProvider> visible) {
        Benchmark benchmark = scheme.getBenchmark();
        Scheme successor = scheme.getMergedIntoScheme();
        return new Fund(scheme, plans,
                benchmark != null && visible.containsKey(benchmark.getProviderCode()) ? benchmark : null,
                successor != null && visible.containsKey(successor.getProviderCode()) ? successor : null);
    }

    private static List<DataProvider> sourcesOf(Stream<String> codes, Map<String, DataProvider> visible) {
        return codes.distinct().sorted().map(visible::get).toList();
    }

    /**
     * @param benchmark  null when none is known or its source may not be shown
     * @param mergedInto null unless the scheme was merged and the successor is known and may be shown
     */
    public record Fund(Scheme scheme, List<SchemePlan> plans, Benchmark benchmark, Scheme mergedInto) {

        /** Provider of each row that the fund is made of. */
        Stream<String> rows() {
            return Stream.concat(
                            Stream.of(scheme, scheme.getAmc(), scheme.getCategory(), benchmark, mergedInto),
                            plans.stream())
                    .filter(Objects::nonNull)
                    .map(SourcedEntity::getProviderCode);
        }
    }

    public record AmcSummary(Amc amc, long schemes) {
    }

    public record FundPage(List<Fund> funds, long total, List<DataProvider> sources) {
    }

    /** @param sources every source of the data */
    public record Sourced<T>(T data, List<DataProvider> sources) {
    }
}
