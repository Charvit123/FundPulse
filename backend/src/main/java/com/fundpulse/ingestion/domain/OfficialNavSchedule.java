package com.fundpulse.ingestion.domain;

import com.fundpulse.ingestion.api.Trigger;
import com.fundpulse.shared.api.ScheduledJob;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Every half hour in the evening, while funds publish, and twice the next morning for late ones. It also runs on
 * holidays, because some funds publish for every calendar day and Friday's late NAVs arrive on Saturday.
 */
@Component
@ConditionalOnProperty(name = "fundpulse.official-nav-ingestion.enabled", havingValue = "true")
class OfficialNavSchedule {

    private static final String IST = "Asia/Kolkata";

    private final OfficialNavIngestion ingestion;

    OfficialNavSchedule(OfficialNavIngestion ingestion) {
        this.ingestion = ingestion;
    }

    @ScheduledJob(OfficialNavIngestion.JOB)
    @Scheduled(cron = "0 0/30 20-23 * * *", zone = IST)
    @Scheduled(cron = "0 30 7,10 * * *", zone = IST)
    void run() {
        ingestion.run(Trigger.SCHEDULE);
    }
}
