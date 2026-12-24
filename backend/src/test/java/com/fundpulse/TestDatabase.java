package com.fundpulse;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * PostgreSQL in Docker, or the empty database named by FUNDPULSE_TEST_DB_URL, FUNDPULSE_TEST_DB_USERNAME and
 * FUNDPULSE_TEST_DB_PASSWORD where Docker is not available.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestDatabase {

    private static final String URL = System.getenv("FUNDPULSE_TEST_DB_URL");

    @Bean
    DynamicPropertyRegistrar databaseProperties() {
        if (URL != null) {
            return registry -> {
                registry.add("spring.datasource.url", () -> URL);
                registry.add("spring.datasource.username", () -> System.getenv("FUNDPULSE_TEST_DB_USERNAME"));
                registry.add("spring.datasource.password", () -> System.getenv("FUNDPULSE_TEST_DB_PASSWORD"));
            };
        }
        PostgreSQLContainer container = Shared.CONTAINER;
        return registry -> {
            registry.add("spring.datasource.url", container::getJdbcUrl);
            registry.add("spring.datasource.username", container::getUsername);
            registry.add("spring.datasource.password", container::getPassword);
        };
    }

    /** One container for all test classes. Testcontainers removes it when the JVM ends. */
    private static final class Shared {
        static final PostgreSQLContainer CONTAINER = new PostgreSQLContainer("postgres:17");

        static {
            CONTAINER.start();
        }
    }
}
