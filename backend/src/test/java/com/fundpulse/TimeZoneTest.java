package com.fundpulse;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.DriverManager;
import java.util.TimeZone;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;

/** Windows in India reports the zone Asia/Calcutta, which the image of PostgreSQL does not know. */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestDatabase.class)
class TimeZoneTest {

    private final TimeZone before = TimeZone.getDefault();

    @Autowired
    private Environment environment;

    @AfterEach
    void restore() {
        TimeZone.setDefault(before);
    }

    @Test
    void connectsFromAComputerWithTheOldNameOfTheIndianZone() throws Exception {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Calcutta"));

        FundPulseApplication.useUtc();

        try (var connection = DriverManager.getConnection(
                environment.getRequiredProperty("spring.datasource.url"),
                environment.getRequiredProperty("spring.datasource.username"),
                environment.getRequiredProperty("spring.datasource.password"));
                var result = connection.createStatement().executeQuery("SHOW TimeZone")) {
            assertThat(result.next()).isTrue();
            assertThat(result.getString(1)).isEqualTo("UTC");
        }
    }
}
