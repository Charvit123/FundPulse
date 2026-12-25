package com.fundpulse.shared.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/** Builds the one error format of the API: RFC 9457 with a stable code and the request ID. */
final class Problems {

    private Problems() {
    }

    static ProblemDetail create(HttpStatusCode status, String detail, HttpServletRequest request) {
        return complete(ProblemDetail.forStatusAndDetail(status, detail), ErrorCode.of(status), request);
    }

    static ProblemDetail invalidFields(HttpStatusCode status, List<FieldProblem> errors, HttpServletRequest request) {
        String detail = errors.stream()
                .map(error -> error.field() + " " + error.message() + ".")
                .distinct()
                .reduce((a, b) -> a + " " + b)
                .orElse("The request is not valid.");
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("errors", errors);
        return complete(problem, ErrorCode.VALIDATION_FAILED, request);
    }

    static ProblemDetail complete(ProblemDetail problem, ErrorCode code, HttpServletRequest request) {
        problem.setProperty("code", code);
        problem.setProperty("requestId", RequestIdFilter.idOf(request));
        return problem;
    }

    record FieldProblem(String field, String message) {
    }
}
