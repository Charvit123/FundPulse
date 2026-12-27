package com.fundpulse.fund.domain;

import com.fundpulse.fund.api.OptionType;
import com.fundpulse.fund.api.PlanIdentity;
import com.fundpulse.fund.api.PlanProfile;
import com.fundpulse.fund.api.SchemePlans;
import com.fundpulse.fund.api.SchemeProfile;
import com.fundpulse.fund.persistence.FundCategoryRepository;
import com.fundpulse.fund.persistence.FundCategory;
import com.fundpulse.fund.persistence.Scheme;
import com.fundpulse.fund.persistence.SchemeFilters;
import com.fundpulse.fund.persistence.SchemePlan;
import com.fundpulse.fund.persistence.SchemePlanRepository;
import com.fundpulse.fund.persistence.SchemePlanRepository.Identity;
import com.fundpulse.fund.persistence.SchemeRepository;
import com.fundpulse.fund.persistence.SchemeRepository.SchemeName;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class SchemePlanLookup implements SchemePlans {

    private final DataProviders providers;
    private final SchemeRepository schemes;
    private final SchemePlanRepository plans;
    private final FundCategoryRepository categories;

    SchemePlanLookup(DataProviders providers, SchemeRepository schemes, SchemePlanRepository plans,
            FundCategoryRepository categories) {
        this.providers = providers;
        this.schemes = schemes;
        this.plans = plans;
        this.categories = categories;
    }

    @Override
    public Map<String, PlanIdentity> byCode() {
        return plans.findIdentities().stream().collect(Collectors.toMap(Identity::getSchemeCode, plan -> new PlanIdentity(
                plan.getId(),
                Stream.of(plan.getIsin(), plan.getIsinReinvestment()).filter(Objects::nonNull)
                        .collect(Collectors.toSet()))));
    }

    @Override
    public Map<Long, String> schemeNames(long amcId) {
        return schemes.findNames(amcId).stream().collect(Collectors.toMap(SchemeName::getId, SchemeName::getName));
    }

    @Override
    public Optional<Long> findVisible(String schemeCode) {
        return Optional.ofNullable(findVisible(List.of(schemeCode)).get(schemeCode)).map(PlanProfile::id);
    }

    /** Uses the same rule as the fund list, so that a hidden fund cannot be reached through its NAV. */
    @Override
    public Map<String, PlanProfile> findVisible(Collection<String> schemeCodes) {
        List<String> visible = providers.displayable().stream().map(DataProvider::code).toList();
        Map<Long, Scheme> found = schemes.findAll(SchemeFilters.hasCode(schemeCodes, visible), Pageable.unpaged())
                .stream().collect(Collectors.toMap(Scheme::getId, Function.identity()));
        return plans.findVisible(found.keySet(), visible).stream()
                .filter(plan -> schemeCodes.contains(plan.getSchemeCode()))
                .collect(Collectors.toMap(SchemePlan::getSchemeCode,
                        plan -> profile(plan, found.get(plan.getScheme().getId()))));
    }

    @Override
    public Set<String> equityCategories() {
        return categories.findCodes("Equity Scheme",
                providers.displayable().stream().map(DataProvider::code).toList());
    }

    @Override
    public List<PlanProfile> growthPlans(Collection<String> categoryCodes) {
        List<String> visible = providers.displayable().stream().map(DataProvider::code).toList();
        Map<Long, Scheme> found = schemes.findAll(SchemeFilters.inCategories(categoryCodes, visible), Pageable.unpaged())
                .stream().collect(Collectors.toMap(Scheme::getId, Function.identity()));
        return plans.findVisible(found.keySet(), visible).stream()
                .filter(plan -> plan.getOptionType() == OptionType.GROWTH)
                .map(plan -> profile(plan, found.get(plan.getScheme().getId())))
                .toList();
    }

    private static PlanProfile profile(SchemePlan plan, Scheme scheme) {
        FundCategory category = scheme.getCategory();
        return new PlanProfile(plan.getId(), scheme.getId(), scheme.getAmc().getId(), plan.getSchemeCode(),
                plan.getPlanType(), plan.getOptionType(), category == null ? null : category.getCode());
    }

    @Override
    public List<SchemeProfile> inCategories(Collection<String> categoryCodes) {
        List<String> visible = providers.displayable().stream().map(DataProvider::code).toList();
        return schemes.findAll(SchemeFilters.inCategories(categoryCodes, visible), Pageable.unpaged()).stream()
                .map(scheme -> new SchemeProfile(scheme.getId(), scheme.getStructure() == SchemeStructure.OPEN_ENDED,
                        scheme.getStatus() == SchemeStatus.CLOSED || scheme.getStatus() == SchemeStatus.MERGED))
                .toList();
    }

    @Override
    public Running running() {
        return new Running(schemes.findRunningIds(), plans.findRunningIds());
    }
}
