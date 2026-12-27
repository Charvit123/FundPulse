package com.fundpulse;

import java.time.Clock;
import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class FundPulseApplication {

    public static void main(String[] args) {
        useUtc();
        ConfigurableApplicationContext application = SpringApplication.run(FundPulseApplication.class, args);
        if (application.getEnvironment().matchesProfiles("admin-account")) {
            // The command has done its work. See docs/OPERATIONS.md.
            System.exit(SpringApplication.exit(application));
        }
    }

    /**
     * The driver sends the zone of the computer to PostgreSQL. Windows in India calls it Asia/Calcutta, an old name that
     * the image of PostgreSQL does not know, so every connection would be refused. Indian market times name their zone.
     */
    static void useUtc() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
