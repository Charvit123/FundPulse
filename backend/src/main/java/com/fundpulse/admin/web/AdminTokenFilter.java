package com.fundpulse.admin.web;

import com.fundpulse.admin.domain.Actor;
import com.fundpulse.admin.domain.Role;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Recognises an operator by "Authorization: Bearer" and the configured token. Any other request stays anonymous. */
class AdminTokenFilter extends OncePerRequestFilter {

    private static final String SCHEME = "Bearer ";

    private final byte[] token;

    AdminTokenFilter(String token) {
        this.token = token.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (token.length > 0 && header != null && header.startsWith(SCHEME) && matches(header)) {
            signIn(Actor.TOKEN);
        }
        chain.doFilter(request, response);
    }

    /** Makes the actor known for the rest of the request. An operator can also do everything that a viewer can. */
    static void signIn(Actor actor) {
        String[] roles = Arrays.stream(Role.values()).filter(role -> role.compareTo(actor.role()) <= 0)
                .map(role -> "ROLE_" + role).toArray(String[]::new);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                actor, null, AuthorityUtils.createAuthorityList(roles)));
        SecurityContextHolder.setContext(context);
    }

    /** Takes the same time wherever the first difference is. */
    private boolean matches(String header) {
        return MessageDigest.isEqual(token, header.substring(SCHEME.length()).getBytes(StandardCharsets.UTF_8));
    }
}
