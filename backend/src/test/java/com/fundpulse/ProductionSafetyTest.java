package com.fundpulse;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;

/** No database settings are given, which shows that the check comes before any connection. */
class ProductionSafetyTest {

    @Test
    void refusesToStartInProductionWithSyntheticPrices() {
        assertThatThrownBy(() -> new SpringApplicationBuilder(FundPulseApplication.class)
                .profiles("prod")
                .run("--server.port=0", "--fundpulse.market-data.provider=SYNTHETIC",
                        "--fundpulse.price-ingestion.enabled=false"))
                .hasMessageContaining("Synthetic prices must not be used in production");
    }
}
