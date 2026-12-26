package com.fundpulse.admin.web;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

/** Rules for admin addresses. They come before the public rules, which refuse everything here. */
@Configuration
class AdminSecurityConfiguration {

    @Bean
    @Order(1)
    SecurityFilterChain adminApi(HttpSecurity http, AdminSettings settings,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) throws Exception {
        return http
                .securityMatcher("/api/v1/admin/**")
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/official-nav-runs",
                                "/api/v1/admin/portfolio-disclosures", StockPriceController.PATH + "/runs",
                                StockPriceController.PATH + "/daily-runs", StockPriceController.PATH + "/isins",
                                ReconciliationController.PATH)
                        .hasAuthority(AdminTokenFilter.OPERATOR)
                        .requestMatchers(HttpMethod.GET, StockPriceController.PATH + "/health",
                                StockPriceController.PATH + "/runs", "/api/v1/admin/estimation-accuracy")
                        .hasAuthority(AdminTokenFilter.OPERATOR)
                        .requestMatchers(HttpMethod.PUT, StockPriceController.PATH + "/schedule")
                        .hasAuthority(AdminTokenFilter.OPERATOR)
                        .anyRequest().denyAll())
                .addFilterBefore(new AdminTokenFilter(settings.token()), AuthorizationFilter.class)
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, e) -> errors.resolveException(
                                request, response, null, new AccessDeniedException("Refused", e)))
                        .accessDeniedHandler((request, response, e) ->
                                errors.resolveException(request, response, null, e)))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Browsers never add this token by themselves, so another site cannot send a request with it.
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .build();
    }
}
