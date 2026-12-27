package com.fundpulse;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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

    @ParameterizedTest
    @ValueSource(strings = {"staging", "prod"})
    void refusesToStartOnAServerWithDataForPrivateUse(String profile) {
        assertThatThrownBy(() -> new SpringApplicationBuilder(FundPulseApplication.class)
                .profiles(profile)
                .run("--server.port=0", "--fundpulse.fund-data.provider=BHARATSTOCK",
                        "--fundpulse.market-data.provider=NONE"))
                .hasMessageContaining("private use only");
    }

    @ParameterizedTest
    @ValueSource(strings = {"staging", "prod"})
    void refusesToStartOnAServerWithPricesForPrivateUse(String profile) {
        assertThatThrownBy(() -> new SpringApplicationBuilder(FundPulseApplication.class)
                .profiles(profile)
                .run("--server.port=0", "--fundpulse.market-data.provider=UPSTOX"))
                .hasMessageContaining("Upstox prices are for private use only");
    }

    @ParameterizedTest
    @ValueSource(strings = {"staging", "prod"})
    void refusesToShowUncheckedEstimatesOnAServer(String profile) {
        assertThatThrownBy(() -> new SpringApplicationBuilder(FundPulseApplication.class)
                .profiles(profile)
                .run("--server.port=0", "--fundpulse.market-data.provider=NONE",
                        "--fundpulse.indicative-nav.show-unverified=true"))
                .hasMessageContaining("have not passed the accuracy check");
    }
}
