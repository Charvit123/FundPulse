package com.fundpulse.admin.web;

import com.fundpulse.admin.domain.Actor;
import com.fundpulse.admin.domain.Role;
import com.fundpulse.admin.domain.SignInService;
import com.fundpulse.admin.domain.SignInService.Session;
import com.fundpulse.admin.domain.SignInService.TooManySignInsException;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Signs a person in and out. Accounts are made on the server only. */
@Hidden
@RestController
@RequestMapping(AdminSessionController.PATH)
class AdminSessionController {

    static final String PATH = AdminSecurityConfiguration.PATH + "/session";

    private final SignInService signIns;
    private final CookieCsrfTokenRepository csrfTokens;

    AdminSessionController(SignInService signIns, CookieCsrfTokenRepository csrfTokens) {
        this.signIns = signIns;
        this.csrfTokens = csrfTokens;
    }

    /** Also gives the browser the token that every change needs, before anyone has signed in. */
    @GetMapping
    State current(HttpServletRequest request) {
        HttpSession http = request.getSession(false);
        if (http == null || !(http.getAttribute(AdminSessionFilter.ATTRIBUTE) instanceof Session session)) {
            return new State(null);
        }
        return new State(signIns.actorOf(session)
                .map(actor -> new Person(actor.name(), actor.role(), signIns.endOf(session))).orElse(null));
    }

    @PostMapping
    State signIn(@RequestBody Credentials credentials, HttpServletRequest request, HttpServletResponse response) {
        Session session;
        try {
            session = signIns.signIn(text(credentials.username()), text(credentials.password()),
                    text(credentials.code())).orElseThrow(() -> new BadCredentialsException("Refused"));
        } catch (TooManySignInsException e) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Others are signing in. Try again.");
        }
        HttpSession old = request.getSession(false);
        if (old != null) {
            old.invalidate();
        }
        request.getSession(true).setAttribute(AdminSessionFilter.ATTRIBUTE, session);
        csrfTokens.saveToken(csrfTokens.generateToken(request), request, response);
        return current(request);
    }

    @DeleteMapping
    State signOut(@AuthenticationPrincipal Actor actor, HttpServletRequest request) {
        signIns.signedOut(actor);
        request.getSession().invalidate();
        return new State(null);
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    /** @param account null when nobody is signed in */
    record State(Person account) {
    }

    /** @param sessionEndsAt at the latest. It ends earlier after 30 minutes without a request */
    record Person(String username, Role role, Instant sessionEndsAt) {
    }

    record Credentials(String username, String password, String code) {

        /** Keeps the password out of logs. */
        @Override
        public String toString() {
            return "Credentials";
        }
    }
}
