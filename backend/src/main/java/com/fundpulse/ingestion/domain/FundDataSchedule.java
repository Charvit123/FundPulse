package com.fundpulse.ingestion.domain;

import com.fundpulse.ingestion.api.Trigger;
import com.fundpulse.shared.api.ScheduledJob;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Also runs soon after each start, because a computer at home is not always on. */
@Component
@ConditionalOnProperty(name = "fundpulse.fund-data-ingestion.enabled", havingValue = "true")
class FundDataSchedule {

    private final FundDataIngestion ingestion;

    FundDataSchedule(FundDataIngestion ingestion) {
        this.ingestion = ingestion;
    }

    /** A look that finds everything stored makes no request. */
    @ScheduledJob(FundDataIngestion.JOB)
    @Scheduled(initialDelayString = "PT20S", fixedDelayString = "PT6H")
    void fetchFundData() {
        ingestion.run(Trigger.SCHEDULE);
    }
}
