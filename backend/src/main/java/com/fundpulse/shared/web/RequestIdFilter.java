package com.fundpulse.shared.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Gives every request an ID, which appears in its log lines, its response header and any error body.
 * Runs before security, so refused requests have one too.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class RequestIdFilter extends OncePerRequestFilter {

    static final String HEADER = "X-Request-Id";
    static final String MDC_KEY = "requestId";

    private static final String ATTRIBUTE = RequestIdFilter.class.getName();
    /** Anything else from a client is replaced, so that it cannot forge log lines. */
    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9-]{8,64}");

    private static final Logger log = LoggerFactory.getLogger(RequestIdFilter.class);

    static String idOf(HttpServletRequest request) {
        return (String) request.getAttribute(ATTRIBUTE);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String received = request.getHeader(HEADER);
        String id = received != null && SAFE_ID.matcher(received).matches() ? received : UUID.randomUUID().toString();
        request.setAttribute(ATTRIBUTE, id);
        response.setHeader(HEADER, id);
        long start = System.nanoTime();
        boolean completed = false;
        try (var ignored = MDC.putCloseable(MDC_KEY, id)) {
            try {
                chain.doFilter(request, response);
                completed = true;
            } finally {
                logRequest(request, completed ? response.getStatus() : 500, start);
            }
        }
    }

    /** Leaves out the query string and the client address. Health checks are logged at debug level only. */
    private static void logRequest(HttpServletRequest request, int status, long start) {
        String path = request.getRequestURI();
        var level = path.startsWith("/actuator/") ? log.atDebug() : log.atInfo();
        level.log("{} {} {} {}ms", request.getMethod(), path, status,
                Duration.ofNanos(System.nanoTime() - start).toMillis());
    }
}
