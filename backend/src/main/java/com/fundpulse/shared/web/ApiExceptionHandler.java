package com.fundpulse.shared.web;

import com.fundpulse.shared.api.InvalidInputException;
import com.fundpulse.shared.api.ResourceNotFoundException;
import com.fundpulse.shared.web.Problems.FieldProblem;
import jakarta.servlet.http.HttpServletRequest;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.tomcat.util.http.InvalidParameterException;
import org.hibernate.TransactionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Turns every exception into the standard error format, without revealing internal details. */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /** SQL states of text and of JSON with the character number 0, which JSON allows and PostgreSQL does not. */
    private static final Set<String> UNSTORABLE_TEXT = Set.of("22021", "22P05");

    @ExceptionHandler
    ResponseEntity<ProblemDetail> notFound(ResourceNotFoundException e, HttpServletRequest request) {
        return respond(HttpStatus.NOT_FOUND, e.getMessage(), request);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> invalidInput(InvalidInputException e, HttpServletRequest request) {
        return ResponseEntity.badRequest().body(Problems.invalidFields(HttpStatus.BAD_REQUEST,
                List.of(new FieldProblem(e.getField(), e.getMessage())), request));
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> signInRequired(AuthenticationException e, HttpServletRequest request) {
        return respond(HttpStatus.UNAUTHORIZED, "Sign in to use this address.", request);
    }

    /** Does not say which part was wrong, or whether the account exists. */
    @ExceptionHandler
    ResponseEntity<ProblemDetail> signInRefused(BadCredentialsException e, HttpServletRequest request) {
        return respond(HttpStatus.UNAUTHORIZED, "The sign-in was refused.", request);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> denied(AccessDeniedException e, HttpServletRequest request) {
        return respond(HttpStatus.FORBIDDEN, "This address or method is not available.", request);
    }

    @ExceptionHandler({
            DataAccessResourceFailureException.class,
            TransientDataAccessException.class,
            CannotCreateTransactionException.class})
    ResponseEntity<ProblemDetail> databaseUnavailable(Exception e, HttpServletRequest request) {
        log.error("The database is not available", e);
        return respond(HttpStatus.SERVICE_UNAVAILABLE, "The data is not available right now. Try again soon.",
                request);
    }

    /** The query string cannot be read, for example because it is not UTF-8. */
    @ExceptionHandler
    ResponseEntity<ProblemDetail> unreadableParameters(InvalidParameterException e, HttpServletRequest request) {
        HttpStatus status = HttpStatus.resolve(e.getErrorCode());
        return respond(status != null && status.is4xxClientError() ? status : HttpStatus.BAD_REQUEST,
                "The request could not be read.", request);
    }

    /** Tells a lost connection and text that cannot be stored apart from errors of our own. */
    @ExceptionHandler
    ResponseEntity<ProblemDetail> databaseFailed(DataAccessException e, HttpServletRequest request) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            // Ending a transaction only fails when the connection is gone, for example when the database restarts.
            if (cause instanceof TransactionException) {
                return databaseUnavailable(e, request);
            }
            if (cause instanceof SQLException sql && sql.getSQLState() != null) {
                if (sql.getSQLState().startsWith("08") || sql.getSQLState().startsWith("57P")) {
                    return databaseUnavailable(e, request);
                }
                if (UNSTORABLE_TEXT.contains(sql.getSQLState())) {
                    return respond(HttpStatus.BAD_REQUEST, "The request has a character that is not allowed.", request);
                }
            }
        }
        return unexpected(e, request);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> unexpected(Exception e, HttpServletRequest request) {
        log.error("Unexpected error", e);
        return respond(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong on the server.", request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldProblem> errors = e.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> new FieldProblem(
                                result.getMethodParameter().getParameterName(), error.getDefaultMessage())))
                .toList();
        return handleExceptionInternal(e, Problems.invalidFields(status, errors, servletRequest(request)), headers,
                status, request);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldProblem> errors = e.getFieldErrors().stream()
                .map(error -> new FieldProblem(error.getField(), error.getDefaultMessage()))
                .toList();
        return handleExceptionInternal(e, Problems.invalidFields(status, errors, servletRequest(request)), headers,
                status, request);
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException e, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        if (!(e instanceof MethodArgumentTypeMismatchException argument)) {
            return super.handleTypeMismatch(e, headers, status, request);
        }
        List<FieldProblem> errors = List.of(new FieldProblem(argument.getName(), expected(argument.getRequiredType())));
        return handleExceptionInternal(e, Problems.invalidFields(status, errors, servletRequest(request)), headers,
                status, request);
    }

    private static String expected(Class<?> type) {
        return type != null && type.isEnum()
                ? "must be one of " + Arrays.stream(type.getEnumConstants()).map(Object::toString)
                        .collect(Collectors.joining(", "))
                : "has the wrong type";
    }

    @Override
    protected ResponseEntity<Object> handleNoResourceFoundException(
            NoResourceFoundException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return handleExceptionInternal(e, Problems.create(status, "This address does not exist.",
                servletRequest(request)), headers, status, request);
    }

    /** Every exception that Spring MVC itself raises ends here. */
    @Override
    protected ResponseEntity<Object> createResponseEntity(
            Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (status.is5xxServerError()) {
            log.error("Request failed with status {}", status.value());
        }
        if (body instanceof ProblemDetail problem
                && (problem.getProperties() == null || !problem.getProperties().containsKey("code"))) {
            Problems.complete(problem, ErrorCode.of(status), servletRequest(request));
        }
        return super.createResponseEntity(body, headers, status, request);
    }

    private static ResponseEntity<ProblemDetail> respond(
            HttpStatus status, String detail, HttpServletRequest request) {
        return ResponseEntity.status(status).body(Problems.create(status, detail, request));
    }

    private static HttpServletRequest servletRequest(WebRequest request) {
        return ((ServletWebRequest) request).getRequest();
    }
}
