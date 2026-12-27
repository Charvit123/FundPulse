package com.fundpulse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Reads the real configuration files for each environment. Nothing is started. */
class EnvironmentConfigurationTest {

    @ParameterizedTest
    @CsvSource({
            "local,   SYNTHETIC, true,  ",
            "staging, SYNTHETIC, false, ecs",
            "prod,    NONE,      false, ecs"})
    void eachEnvironmentHasItsOwnSettings(String profile, String provider, boolean apiDocs, String logFormat) {
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withPropertyValues("spring.profiles.active=" + profile)
                .run(context -> {
                    var environment = context.getEnvironment();
                    assertThat(environment.getProperty("fundpulse.market-data.provider")).isEqualTo(provider);
                    // Real NAVs and admin access must be switched on deliberately in every environment.
                    assertThat(environment.getProperty("fundpulse.official-nav.provider")).isEqualTo("NONE");
                    assertThat(environment.getProperty("fundpulse.fund-data.provider")).isEqualTo("NONE");
                    assertThat(environment.getProperty("fundpulse.admin.token")).isEmpty();
                    assertThat(environment.getProperty("springdoc.api-docs.enabled", Boolean.class, true))
                            .isEqualTo(apiDocs);
                    assertThat(environment.getProperty("logging.structured.format.console")).isEqualTo(logFormat);
                });
    }

    @ParameterizedTest
    @CsvSource({"staging", "prod"})
    void hostedEnvironmentsHaveNoDefaultDatabase(String profile) {
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withPropertyValues("spring.profiles.active=" + profile)
                .run(context -> assertThatThrownBy(
                        () -> context.getEnvironment().getProperty("spring.datasource.url"))
                        .hasMessageContaining("FUNDPULSE_DB_URL"));
    }
}
