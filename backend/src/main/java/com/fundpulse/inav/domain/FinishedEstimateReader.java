package com.fundpulse.inav.domain;

import com.fundpulse.inav.api.FinishedEstimates;
import com.fundpulse.inav.persistence.EstimateRepository;
import com.fundpulse.inav.persistence.FinishedEstimateRepository;
import com.fundpulse.shared.api.MarketTime;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
class FinishedEstimateReader implements FinishedEstimates {

    private final FinishedEstimateRepository finished;
    private final EstimateRepository estimates;
    private final Clock clock;

    FinishedEstimateReader(FinishedEstimateRepository finished, EstimateRepository estimates, Clock clock) {
        this.finished = finished;
        this.estimates = estimates;
        this.clock = clock;
    }

    @Override
    public String currentMethod() {
        return EquityMethod.VERSION;
    }

    @Override
    public boolean isReleased(String method) {
        return estimates.isReleased(method, MarketTime.dateOf(clock.instant()));
    }

    @Override
    public Map<Long, LocalDate> firstDays(Collection<Long> schemeIds, String method) {
        return finished.firstDays(schemeIds, method);
    }

    @Override
    public Map<Long, FinishedEstimate> lastIntraday(Collection<Long> schemeIds, String method, LocalDate day) {
        return finished.lastIntraday(schemeIds, method, day);
    }

    @Override
    public Map<Long, FinishedEstimate> fromOfficialCloses(Collection<Long> schemeIds, String method, LocalDate day) {
        return finished.fromOfficialCloses(schemeIds, method, day);
    }
}
