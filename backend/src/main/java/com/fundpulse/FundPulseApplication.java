package com.fundpulse;

import java.time.Clock;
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
        ConfigurableApplicationContext application = SpringApplication.run(FundPulseApplication.class, args);
        if (application.getEnvironment().matchesProfiles("admin-account")) {
            // The command has done its work. See docs/OPERATIONS.md.
            System.exit(SpringApplication.exit(application));
        }
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
