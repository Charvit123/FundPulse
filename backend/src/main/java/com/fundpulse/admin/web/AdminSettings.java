package com.fundpulse.admin.web;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** @param token secret that an operator sends with each request. Empty switches all admin addresses off */
@Validated
@ConfigurationProperties("fundpulse.admin")
record AdminSettings(
        @NotNull @Pattern(regexp = "|[\\x21-\\x7E]{32,200}", message = "must have 32 to 200 visible characters")
        String token) {

    /** Keeps the token out of logs and error messages. */
    @Override
    public String toString() {
        return "AdminSettings[token=" + (token.isEmpty() ? "none" : "set") + "]";
    }
}
