package com.fundpulse.shared.web;

import org.springframework.http.HttpStatusCode;

/** Stable codes that clients may rely on. Titles and details may be reworded. */
enum ErrorCode {
    VALIDATION_FAILED,
    INVALID_REQUEST,
    /** Only for admin addresses. */
    SIGN_IN_REQUIRED,
    ACCESS_DENIED,
    NOT_FOUND,
    METHOD_NOT_ALLOWED,
    TOO_MANY_REQUESTS,
    SERVICE_UNAVAILABLE,
    INTERNAL_ERROR;

    static ErrorCode of(HttpStatusCode status) {
        return switch (status.value()) {
            case 401 -> SIGN_IN_REQUIRED;
            case 403 -> ACCESS_DENIED;
            case 404 -> NOT_FOUND;
            case 405 -> METHOD_NOT_ALLOWED;
            case 429 -> TOO_MANY_REQUESTS;
            case 503 -> SERVICE_UNAVAILABLE;
            default -> status.is4xxClientError() ? INVALID_REQUEST : INTERNAL_ERROR;
        };
    }
}
