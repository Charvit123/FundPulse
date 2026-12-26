package com.fundpulse.admin.web;

import com.fundpulse.admin.domain.AdminSettings;
import com.fundpulse.admin.domain.Role;
import com.fundpulse.admin.domain.SignInService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Rules for admin addresses. They come before the public rules, which refuse everything here. Whatever is added below
 * this path is closed to visitors: reading needs a viewer, and everything else needs an operator.
 */
@Configuration
class AdminSecurityConfiguration {

    static final String PATH = "/api/v1/admin";

    /** Scripts send the shared token. Such a request never uses a session, so it needs no protection against CSRF. */
    @Bean
    @Order(1)
    SecurityFilterChain adminToken(HttpSecurity http, AdminSettings settings,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) throws Exception {
        return withoutLoginPages(http)
                .securityMatcher(request -> isAdmin(request) && request.getHeader(HttpHeaders.AUTHORIZATION) != null)
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(AdminSessionController.PATH).denyAll()
                        .requestMatchers(HttpMethod.GET).hasRole(Role.VIEWER.name())
                        .anyRequest().hasRole(Role.OPERATOR.name()))
                .addFilterBefore(new AdminTokenFilter(settings.token()), AuthorizationFilter.class)
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, e) -> errors.resolveException(
                                request, response, null, new AccessDeniedException("Refused", e)))
                        .accessDeniedHandler((request, response, e) ->
                                errors.resolveException(request, response, null, e)))
                .csrf(AbstractHttpConfigurer::disable)
                .build();
    }

    /** People sign in and get a cookie. */
    @Bean
    @Order(2)
    SecurityFilterChain adminSession(HttpSecurity http, SignInService signIns, CookieCsrfTokenRepository csrfTokens,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) throws Exception {
        return withoutLoginPages(http)
                .securityMatcher(AdminSecurityConfiguration::isAdmin)
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(HttpMethod.GET, AdminSessionController.PATH).permitAll()
                        .requestMatchers(HttpMethod.POST, AdminSessionController.PATH).permitAll()
                        .requestMatchers(HttpMethod.DELETE, AdminSessionController.PATH).hasRole(Role.VIEWER.name())
                        .requestMatchers(HttpMethod.GET).hasRole(Role.VIEWER.name())
                        .anyRequest().hasRole(Role.OPERATOR.name()))
                .addFilterBefore(new AdminSessionFilter(signIns, errors), AuthorizationFilter.class)
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, e) ->
                                errors.resolveException(request, response, null, e))
                        .accessDeniedHandler((request, response, e) ->
                                errors.resolveException(request, response, null, e)))
                // Another site could make a browser send the cookie. It cannot read or send this second token.
                .csrf(csrf -> csrf.spa().csrfTokenRepository(csrfTokens))
                .build();
    }

    @Bean
    CookieCsrfTokenRepository csrfTokens(AdminSettings settings) {
        CookieCsrfTokenRepository tokens = CookieCsrfTokenRepository.withHttpOnlyFalse();
        tokens.setCookiePath("/");
        tokens.setCookieCustomizer(cookie -> cookie.secure(settings.secureCookies()).sameSite("Strict"));
        return tokens;
    }

    private static boolean isAdmin(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.equals(PATH) || path.startsWith(PATH + "/");
    }

    private static HttpSecurity withoutLoginPages(HttpSecurity http) throws Exception {
        return http
                // AdminSessionFilter reads the session. Spring Security must not keep a second state in it.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable);
    }
}
