package com.fundpulse.inav.domain;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "fundpulse.indicative-nav.enabled", havingValue = "true")
class EstimateSchedule {

    private final EstimateJob job;

    EstimateSchedule(EstimateJob job) {
        this.job = job;
    }

    @Scheduled(initialDelayString = "PT20S", fixedDelayString = "${fundpulse.indicative-nav.interval}")
    void estimate() {
        job.run();
    }
}
