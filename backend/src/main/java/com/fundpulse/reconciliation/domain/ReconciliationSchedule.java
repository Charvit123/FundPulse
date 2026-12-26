package com.fundpulse.reconciliation.domain;

import com.fundpulse.shared.api.ScheduledJob;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * A quarter of an hour after each evening run that fetches NAVs, and twice the next morning: after late closes and
 * NAVs, and at 11:05, when a missing NAV counts as overdue.
 */
@Component
@ConditionalOnProperty(name = "fundpulse.reconciliation.enabled", havingValue = "true")
class ReconciliationSchedule {

    private static final String IST = "Asia/Kolkata";

    private final ReconciliationService service;

    ReconciliationSchedule(ReconciliationService service) {
        this.service = service;
    }

    @ScheduledJob("RECONCILIATION")
    @Scheduled(cron = "0 15/30 20-23 * * *", zone = IST)
    @Scheduled(cron = "0 45 8 * * *", zone = IST)
    @Scheduled(cron = "0 5 11 * * *", zone = IST)
    void run() {
        service.runOnSchedule();
    }
}
