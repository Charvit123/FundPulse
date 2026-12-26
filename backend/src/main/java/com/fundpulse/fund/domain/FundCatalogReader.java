package com.fundpulse.fund.domain;

import com.fundpulse.fund.api.FundCatalog;
import com.fundpulse.fund.api.PlanProfile;
import com.fundpulse.fund.domain.FundMasterService.Fund;
import com.fundpulse.fund.domain.FundMasterService.Sourced;
import com.fundpulse.fund.persistence.FundCategory;
import com.fundpulse.fund.persistence.Scheme;
import com.fundpulse.fund.persistence.SchemePlan;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Uses the same reads as the fund pages, so that nothing is shown elsewhere that they would hide. */
@Service
@Transactional(readOnly = true)
class FundCatalogReader implements FundCatalog {

    private final FundMasterService funds;

    FundCatalogReader(FundMasterService funds) {
        this.funds = funds;
    }

    @Override
    public Map<String, PlanDescription> describe(Collection<String> schemeCodes) {
        return funds.funds(schemeCodes).entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> description(entry.getValue())));
    }

    @Override
    public List<PlanDescription> onePlanPerFund() {
        return funds.currentFunds().stream().map(FundCatalogReader::description).toList();
    }

    private static PlanDescription description(Sourced<Fund> sourced) {
        Fund fund = sourced.data();
        Scheme scheme = fund.scheme();
        SchemePlan plan = fund.plans().getFirst();
        FundCategory category = scheme.getCategory();
        return new PlanDescription(
                new PlanProfile(plan.getId(), scheme.getId(), scheme.getAmc().getId(), plan.getSchemeCode(),
                        plan.getPlanType(), plan.getOptionType(), category == null ? null : category.getCode()),
                scheme.getName(), scheme.getAmc().getCode(), scheme.getAmc().getName(),
                category == null ? null
                        : new Category(category.getCode(), category.getGroupName(), category.getName()),
                fund.benchmark() == null ? null : fund.benchmark().getName(),
                fund.benchmark() == null ? null : fund.benchmark().getId(),
                plan.getSourcePlan(), plan.getSourceOption(),
                scheme.getStatus() == SchemeStatus.CLOSED || scheme.getStatus() == SchemeStatus.MERGED,
                sourced.sources());
    }
}
