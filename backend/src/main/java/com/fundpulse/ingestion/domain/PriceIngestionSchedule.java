package com.fundpulse.ingestion.domain;

import com.fundpulse.shared.api.ScheduledJob;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "fundpulse.price-ingestion.enabled", havingValue = "true")
class PriceIngestionSchedule {

    private static final String IST = "Asia/Kolkata";

    private final PriceIngestion prices;
    private final DailyPriceIngestion dailyPrices;

    PriceIngestionSchedule(PriceIngestion prices, DailyPriceIngestion dailyPrices) {
        this.prices = prices;
        this.dailyPrices = dailyPrices;
    }

    @ScheduledJob(PriceIngestion.JOB)
    @Scheduled(initialDelayString = "PT5S", fixedDelayString = "${fundpulse.price-ingestion.interval}")
    void fetchPrices() {
        prices.run();
    }

    /**
     * NSE does not say when its file is ready, so there are several attempts, the last one before the next session. One
     * more soon after each start, because a computer at home may be off at these times.
     */
    @ScheduledJob(DailyPriceIngestion.JOB)
    @Scheduled(initialDelayString = "PT90S")
    @Scheduled(cron = "0 15 17,19,21 * * *", zone = IST)
    @Scheduled(cron = "0 45 7 * * *", zone = IST)
    void fetchDailyPrices() {
        dailyPrices.run();
    }
}
