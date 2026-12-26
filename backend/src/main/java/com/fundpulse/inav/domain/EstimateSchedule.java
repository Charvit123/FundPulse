package com.fundpulse.inav.domain;

import com.fundpulse.shared.api.ScheduledJob;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "fundpulse.indicative-nav.enabled", havingValue = "true")
class EstimateSchedule {

    private final EstimateJob job;
    private final ClosingEstimateJob closingJob;

    EstimateSchedule(EstimateJob job, ClosingEstimateJob closingJob) {
        this.job = job;
        this.closingJob = closingJob;
    }

    @ScheduledJob("INDICATIVE_NAV")
    @Scheduled(initialDelayString = "PT20S", fixedDelayString = "${fundpulse.indicative-nav.interval}")
    void estimate() {
        job.run();
    }

    /** Half an hour after each attempt to fetch the official closes. */
    @ScheduledJob("CLOSING_ESTIMATE")
    @Scheduled(cron = "0 45 17,19,21 * * *", zone = "Asia/Kolkata")
    @Scheduled(cron = "0 15 8 * * *", zone = "Asia/Kolkata")
    void estimateFromCloses() {
        closingJob.run();
    }
}
