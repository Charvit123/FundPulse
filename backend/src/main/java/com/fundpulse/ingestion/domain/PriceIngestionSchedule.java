package com.fundpulse.ingestion.domain;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "fundpulse.price-ingestion.enabled", havingValue = "true")
class PriceIngestionSchedule {

    private final PriceIngestion ingestion;

    PriceIngestionSchedule(PriceIngestion ingestion) {
        this.ingestion = ingestion;
    }

    @Scheduled(initialDelayString = "PT5S", fixedDelayString = "${fundpulse.price-ingestion.interval}")
    void run() {
        ingestion.run();
    }
}
