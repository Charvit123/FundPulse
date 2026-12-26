package com.fundpulse.shared.web;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Public research data is readable by anyone. Everything not listed here is denied.
 * The admin module has its own filter chains for /api/v1/admin.
 */
@Configuration
class SecurityConfiguration {

    @Bean
    SecurityFilterChain publicApi(HttpSecurity http,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) throws Exception {
        return http
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(HttpMethod.GET, "/api/v1/market-data/**", "/api/v1/market/**",
                                "/api/v1/estimation-accuracy/**")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/funds/**", "/api/v1/amcs/**", "/api/v1/fund-categories").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                        .permitAll()
                        .requestMatchers("/error").permitAll()
                        .anyRequest().denyAll())
                // Nobody can log in here, so a refused visitor gets the standard error, not a request to log in.
                .exceptionHandling(handling -> handling.authenticationEntryPoint((request, response, e) ->
                        errors.resolveException(request, response, null, new AccessDeniedException("Refused", e))))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // No cookies or logins exist on this chain, so there is no session for CSRF to abuse.
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .build();
    }

    /** The admin module checks its own accounts. This stops Spring Boot from creating a default user. */
    @Bean
    UserDetailsService noUsers() {
        return new InMemoryUserDetailsManager();
    }
}
