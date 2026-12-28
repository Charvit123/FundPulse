package com.fundpulse.admin.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.PrintWriter;
import java.io.StringWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class AdminSettingsTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(Settings.class);

    /** A mistyped secret stops the start, and the message must not have it. */
    @ParameterizedTest
    @ValueSource(strings = {"token", "code-key"})
    void aSecretThatIsTooShortIsNotPrinted(String name) {
        runner.withPropertyValues("fundpulse.admin." + name + "=tooShortSecret").run(context -> {
            assertThat(context).hasFailed();
            StringWriter text = new StringWriter();
            context.getStartupFailure().printStackTrace(new PrintWriter(text));
            assertThat(text.toString()).contains("must be empty or have 32 to 200").doesNotContain("tooShortSecret");
        });
    }

    @Test
    void onlyLocalDevelopmentIsLessStrict() {
        for (String profile : new String[] {"staging", "prod", "default"}) {
            runner.withPropertyValues("spring.profiles.active=" + profile).run(context -> {
                AdminSettings settings = context.getBean(AdminSettings.class);
                assertThat(settings.requireCode()).as(profile).isTrue();
                assertThat(settings.secureCookies()).as(profile).isTrue();
                assertThat(settings.shortestPassword()).as(profile).isEqualTo(14);
                assertThat(context.getEnvironment().getProperty("server.servlet.session.cookie.secure"))
                        .isEqualTo("true");
            });
        }
        runner.withPropertyValues("spring.profiles.active=local").run(context -> {
            assertThat(context.getBean(AdminSettings.class).requireCode()).isFalse();
            assertThat(context.getBean(AdminSettings.class).shortestPassword()).isEqualTo(8);
        });
    }

    @EnableConfigurationProperties(AdminSettings.class)
    static class Settings {
    }
}
