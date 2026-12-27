package com.fundpulse.sourcing.domain;

import com.fundpulse.sourcing.api.FundDataProviderSettings;
import com.fundpulse.sourcing.api.PriceProviderSettings;
import com.fundpulse.sourcing.api.PriceProviderSettings.Provider;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/** Stops a start with data that must not be used there, before anything connects to the database. */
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

    /** Staging is included, because other people can reach it. */
    @Bean
    static BeanFactoryPostProcessor refusePrivateDataOnServers(Environment environment) {
        return beans -> {
            if (!environment.acceptsProfiles(Profiles.of("hosted"))) {
                return;
            }
            boolean privateFundData = Binder.get(environment)
                    .bind("fundpulse.fund-data", FundDataProviderSettings.class)
                    .map(settings -> settings.provider() == FundDataProviderSettings.Provider.BHARATSTOCK)
                    .orElse(false);
            if (privateFundData) {
                throw new IllegalStateException("BharatStock's free plan is for private use only and must not be used "
                        + "on a server. Unset FUNDPULSE_FUND_DATA_PROVIDER.");
            }
            boolean privatePrices = Binder.get(environment)
                    .bind("fundpulse.market-data", PriceProviderSettings.class)
                    .map(settings -> settings.provider() == PriceProviderSettings.Provider.UPSTOX)
                    .orElse(false);
            if (privatePrices) {
                throw new IllegalStateException("Upstox prices are for private use only and must not be used on a "
                        + "server. Choose another FUNDPULSE_PRICE_PROVIDER.");
            }
            if (environment.getProperty("fundpulse.indicative-nav.show-unverified", Boolean.class, false)) {
                throw new IllegalStateException("Estimates that have not passed the accuracy check must not be shown "
                        + "on a server. Unset FUNDPULSE_SHOW_UNVERIFIED_ESTIMATES.");
            }
        };
    }
}
