package com.talentOS.talentos.common.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

/**
 * Stable, machine-readable error codes returned to API clients.
 * Clients (e.g. the Angular frontend) should branch on {@code code}, never on {@code message}.
 * Default messages are safe to expose: they never contain internal details.
 */
public enum ErrorCode {

    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "Validation failed"),
    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST, "Malformed request body"),
    INVALID_PARAMETER(HttpStatus.BAD_REQUEST, "Invalid request parameter"),
    BAD_REQUEST(HttpStatus.BAD_REQUEST, "Bad request"),
    /** Emailed link unknown, expired, already used or superseded: deliberately one code for all of them. */
    INVALID_ACCOUNT_TOKEN(HttpStatus.BAD_REQUEST, "This link is invalid or has expired. Please request a new one."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "Authentication required"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "You do not have permission to perform this action"),
    /** Correct password, but the email address has not been verified yet. */
    EMAIL_NOT_VERIFIED(HttpStatus.FORBIDDEN, "Please verify your email address before logging in"),
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "Resource not found"),
    ENDPOINT_NOT_FOUND(HttpStatus.NOT_FOUND, "Endpoint not found"),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "HTTP method not supported for this endpoint"),
    NOT_ACCEPTABLE(HttpStatus.NOT_ACCEPTABLE, "Requested response format is not supported"),
    CONFLICT(HttpStatus.CONFLICT, "Request conflicts with the current state of the resource"),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Content type not supported"),
    /** The uploaded file's CONTENT (checked from its bytes, not its name or declared type) is not an accepted format. */
    UNSUPPORTED_FILE_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "This file type is not accepted"),
    FILE_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "The uploaded file is too large"),
    BUSINESS_RULE_VIOLATION(HttpStatus.UNPROCESSABLE_CONTENT, "Business rule violated"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred");

    private final HttpStatus httpStatus;
    private final String defaultMessage;

    ErrorCode(HttpStatus httpStatus, String defaultMessage) {
        this.httpStatus = httpStatus;
        this.defaultMessage = defaultMessage;
    }

    public HttpStatus httpStatus() {
        return httpStatus;
    }

    public String defaultMessage() {
        return defaultMessage;
    }

    /**
     * Maps framework-level HTTP errors (raised by Spring MVC itself) to our codes.
     */
    public static ErrorCode fromStatus(HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> BAD_REQUEST;
            case 401 -> UNAUTHORIZED;
            case 403 -> FORBIDDEN;
            case 404 -> ENDPOINT_NOT_FOUND;
            case 405 -> METHOD_NOT_ALLOWED;
            case 406 -> NOT_ACCEPTABLE;
            case 409 -> CONFLICT;
            case 413 -> FILE_TOO_LARGE;
            case 415 -> UNSUPPORTED_MEDIA_TYPE;
            default -> status.is4xxClientError() ? BAD_REQUEST : INTERNAL_ERROR;
        };
    }
}
