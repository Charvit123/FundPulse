package com.fundpulse.admin.web;

import com.fundpulse.admin.domain.Actor;
import com.fundpulse.admin.domain.SignInService;
import com.fundpulse.admin.domain.SignInService.Session;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import org.springframework.dao.DataAccessException;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

/** Looks the account up on every request, so that a disabled account or a new password ends its sessions at once. */
class AdminSessionFilter extends OncePerRequestFilter {

    static final String ATTRIBUTE = Session.class.getName();

    private final SignInService signIns;
    private final HandlerExceptionResolver errors;

    AdminSessionFilter(SignInService signIns, HandlerExceptionResolver errors) {
        this.signIns = signIns;
        this.errors = errors;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        HttpSession http = request.getSession(false);
        if (http != null && http.getAttribute(ATTRIBUTE) instanceof Session session) {
            Actor actor;
            try {
                actor = signIns.actorOf(session).orElse(null);
            } catch (DataAccessException e) {
                errors.resolveException(request, response, null, e);
                return;
            }
            if (actor == null) {
                http.invalidate();
            } else {
                AdminTokenFilter.signIn(actor);
            }
        }
        chain.doFilter(request, response);
    }
}
