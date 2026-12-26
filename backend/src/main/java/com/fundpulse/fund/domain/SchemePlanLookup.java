package com.fundpulse.fund.domain;

import com.fundpulse.fund.api.PlanIdentity;
import com.fundpulse.fund.api.SchemePlans;
import com.fundpulse.fund.persistence.SchemeFilters;
import com.fundpulse.fund.persistence.SchemePlan;
import com.fundpulse.fund.persistence.SchemePlanRepository;
import com.fundpulse.fund.persistence.SchemePlanRepository.Identity;
import com.fundpulse.fund.persistence.SchemeRepository;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class SchemePlanLookup implements SchemePlans {

    private final DataProviders providers;
    private final SchemeRepository schemes;
    private final SchemePlanRepository plans;

    SchemePlanLookup(DataProviders providers, SchemeRepository schemes, SchemePlanRepository plans) {
        this.providers = providers;
        this.schemes = schemes;
        this.plans = plans;
    }

    @Override
    public Map<String, PlanIdentity> byCode() {
        return plans.findIdentities().stream().collect(Collectors.toMap(Identity::getSchemeCode, plan -> new PlanIdentity(
                plan.getId(),
                Stream.of(plan.getIsin(), plan.getIsinReinvestment()).filter(Objects::nonNull)
                        .collect(Collectors.toSet()))));
    }

    /** Uses the same rule as the fund list, so that a hidden fund cannot be reached through its NAV. */
    @Override
    public Optional<Long> findVisible(String schemeCode) {
        List<String> visible = providers.displayable().stream().map(DataProvider::code).toList();
        return schemes.findOne(SchemeFilters.hasCode(schemeCode, visible))
                .flatMap(scheme -> plans.findVisible(List.of(scheme.getId()), visible).stream()
                        .filter(plan -> plan.getSchemeCode().equals(schemeCode))
                        .findFirst())
                .map(SchemePlan::getId);
    }
}
