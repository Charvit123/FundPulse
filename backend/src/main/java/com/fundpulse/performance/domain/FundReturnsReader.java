package com.fundpulse.performance.domain;

import com.fundpulse.performance.api.FundReturns;
import com.fundpulse.performance.api.ReturnHistory;
import java.util.List;
import org.springframework.stereotype.Service;

/** Offers the calculations of {@link PerformanceService} to other modules. */
@Service
class FundReturnsReader implements FundReturns, ReturnHistory {

    private final PerformanceService service;

    FundReturnsReader(PerformanceService service) {
        this.service = service;
    }

    @Override
    public Compared compare(List<String> schemeCodes) {
        PerformanceService.Returns returns = service.ofPlans(schemeCodes);
        return new Compared(returns.endDate(), returns.plans().stream()
                .map(plan -> new PlanReturns(plan.plan().schemeCode(), plan.firstNavDate(), plan.unavailable(),
                        plan.periods().stream().map(FundReturnsReader::result).toList()))
                .toList(), returns.sources());
    }

    @Override
    public ComparedGrowth growth(List<String> schemeCodes, GrowthPeriod period) {
        PerformanceService.Growth growth = service.growth(schemeCodes, period);
        return new ComparedGrowth(growth.startDate(), growth.endDate(), growth.plans().stream()
                .map(plan -> new PlanGrowth(plan.plan().schemeCode(), plan.growth().unavailable(), plan.largeChange(),
                        plan.growth().points()))
                .toList(), growth.sources());
    }

    @Override
    public Histories histories(List<String> schemeCodes, int days) {
        return service.histories(schemeCodes, days);
    }

    private static Result result(PeriodReturn result) {
        return new Result(result.period().code(), result.start() == null ? null : result.start().date(),
                result.end() == null ? null : result.end().date(), result.percent(), result.annualised(),
                result.largeChange(), result.unavailable());
    }
}
