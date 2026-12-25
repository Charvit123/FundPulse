package com.fundpulse.sourcing.domain;

import com.fundpulse.sourcing.api.PriceProviderSettings;
import com.fundpulse.sourcing.api.PriceProviderSettings.Provider;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/** Stops a production start with invented prices before anything connects to the database. */
@Configuration
class ProductionDataGuard {

    @Bean
    static BeanFactoryPostProcessor refuseSyntheticPricesInProduction(Environment environment) {
        return beans -> {
            boolean synthetic = Binder.get(environment)
                    .bind("fundpulse.market-data", PriceProviderSettings.class)
                    .map(settings -> settings.provider() == Provider.SYNTHETIC)
                    .orElse(false);
            if (synthetic && environment.acceptsProfiles(Profiles.of("prod"))) {
                throw new IllegalStateException(
                        "Synthetic prices must not be used in production. Set FUNDPULSE_PRICE_PROVIDER.");
            }
        };
    }
}
