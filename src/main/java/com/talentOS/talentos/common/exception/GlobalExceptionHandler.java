package com.talentOS.talentos.common.exception;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Translates every exception thrown while handling a request into an {@link ApiErrorResponse}.
 *
 * <p>Extending {@link ResponseEntityExceptionHandler} means all Spring MVC infrastructure errors
 * (404 unknown route, 405, 415, malformed JSON, type mismatches...) flow through
 * {@link #handleExceptionInternal}, so they get the same body shape as our own errors.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final Clock clock;

    public GlobalExceptionHandler(Clock clock) {
        this.clock = clock;
    }

    // ---- Our own business exceptions ------------------------------------------------------

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiErrorResponse> handleApiException(ApiException ex, HttpServletRequest request) {
        ErrorCode code = ex.getErrorCode();
        log.debug("API exception {} on {} {}: {}", code, request.getMethod(), request.getRequestURI(), ex.getMessage());
        return ResponseEntity
                .status(code.httpStatus())
                .body(body(code.httpStatus().value(), code, ex.getMessage(), request.getRequestURI(), List.of()));
    }

    // ---- Security (also reached from the filter chain via SecurityErrorHandler) -----------

    /** No token, malformed/expired/forged token. Never says which, to avoid helping attackers. */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiErrorResponse> handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
        String message = ex instanceof OAuth2AuthenticationException
                ? "Invalid or expired access token"
                : ErrorCode.UNAUTHORIZED.defaultMessage();
        log.debug("Authentication failed on {} {}: {}", request.getMethod(), request.getRequestURI(), ex.getClass().getSimpleName());
        ErrorCode code = ErrorCode.UNAUTHORIZED;
        return ResponseEntity
                .status(code.httpStatus())
                .header(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .body(body(code.httpStatus().value(), code, message, request.getRequestURI(), List.of()));
    }

    /** Authenticated, but the role is not allowed to do this. */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        log.debug("Access denied on {} {}", request.getMethod(), request.getRequestURI());
        ErrorCode code = ErrorCode.FORBIDDEN;
        return ResponseEntity
                .status(code.httpStatus())
                .body(body(code.httpStatus().value(), code, code.defaultMessage(), request.getRequestURI(), List.of()));
    }

    // ---- Persistence exceptions with a meaningful client-facing status ---------------------

    /** Someone else updated the same row first (@Version mismatch). The client should reload and retry. */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ApiErrorResponse> handleOptimisticLock(ObjectOptimisticLockingFailureException ex,
                                                                 HttpServletRequest request) {
        log.debug("Optimistic lock conflict on {} {}", request.getMethod(), request.getRequestURI());
        ErrorCode code = ErrorCode.CONFLICT;
        return ResponseEntity
                .status(code.httpStatus())
                .body(body(code.httpStatus().value(), code,
                        "The resource was modified by another request. Reload it and try again.",
                        request.getRequestURI(), List.of()));
    }

    /** Safety net for ?sort=unknownField reaching Spring Data (services should whitelist sort fields). */
    @ExceptionHandler(PropertyReferenceException.class)
    public ResponseEntity<ApiErrorResponse> handleUnknownProperty(PropertyReferenceException ex,
                                                                  HttpServletRequest request) {
        ErrorCode code = ErrorCode.INVALID_PARAMETER;
        return ResponseEntity
                .status(code.httpStatus())
                .body(body(code.httpStatus().value(), code,
                        "Unknown property '%s'".formatted(ex.getPropertyName()),
                        request.getRequestURI(), List.of()));
    }

    // ---- Last line of defense: anything we did not anticipate -----------------------------

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpected(Exception ex, HttpServletRequest request) {
        // Full details go to the server log only; the client gets a generic message.
        log.error("Unhandled exception on {} {}", request.getMethod(), request.getRequestURI(), ex);
        ErrorCode code = ErrorCode.INTERNAL_ERROR;
        return ResponseEntity
                .status(code.httpStatus())
                .body(body(code.httpStatus().value(), code, code.defaultMessage(), request.getRequestURI(), List.of()));
    }

    // ---- Spring MVC exceptions that deserve a specific message ----------------------------

    /** @Valid @RequestBody failed. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
                                                                  HttpHeaders headers,
                                                                  HttpStatusCode status,
                                                                  WebRequest request) {
        Stream<ApiFieldError> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new ApiFieldError(error.getField(), error.getDefaultMessage()));
        Stream<ApiFieldError> objectErrors = ex.getBindingResult().getGlobalErrors().stream()
                .map(error -> new ApiFieldError(error.getObjectName(), error.getDefaultMessage()));

        List<ApiFieldError> errors = Stream.concat(fieldErrors, objectErrors)
                .sorted(Comparator.comparing(ApiFieldError::field))
                .toList();

        return validationResponse(errors, headers, status, request);
    }

    /** Constraint annotations directly on controller parameters (e.g. @RequestParam @Min(1) int size) failed. */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
                                                                            HttpHeaders headers,
                                                                            HttpStatusCode status,
                                                                            WebRequest request) {
        List<ApiFieldError> errors = ex.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> new ApiFieldError(
                                result.getMethodParameter().getParameterName(),
                                error.getDefaultMessage())))
                .sorted(Comparator.comparing(ApiFieldError::field))
                .toList();

        return validationResponse(errors, headers, status, request);
    }

    /** Body is not valid JSON, or a value has the wrong JSON type. */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
                                                                  HttpHeaders headers,
                                                                  HttpStatusCode status,
                                                                  WebRequest request) {
        // Never echo the parser message: it exposes internal class names and payload fragments.
        log.debug("Unreadable request body: {}", ex.getMostSpecificCause().getClass().getSimpleName());
        return response(ErrorCode.MALFORMED_REQUEST, ErrorCode.MALFORMED_REQUEST.defaultMessage(),
                headers, status, request);
    }

    /** e.g. GET /api/v1/jobs/abc when the path variable is a Long/UUID. */
    @Override
    protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException ex,
                                                        HttpHeaders headers,
                                                        HttpStatusCode status,
                                                        WebRequest request) {
        String name = ex instanceof MethodArgumentTypeMismatchException mismatch
                ? mismatch.getName()
                : ex.getPropertyName();
        return response(ErrorCode.INVALID_PARAMETER, "Invalid value for parameter '%s'".formatted(name),
                headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleMissingServletRequestParameter(MissingServletRequestParameterException ex,
                                                                          HttpHeaders headers,
                                                                          HttpStatusCode status,
                                                                          WebRequest request) {
        return response(ErrorCode.INVALID_PARAMETER,
                "Required parameter '%s' is missing".formatted(ex.getParameterName()),
                headers, status, request);
    }

    /**
     * Every other Spring MVC exception (404 route, 405, 406, 415, ...) ends up here.
     * We replace Spring's default body with ours, keeping its status and headers (e.g. "Allow" on 405).
     */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex,
                                                             Object body,
                                                             HttpHeaders headers,
                                                             HttpStatusCode statusCode,
                                                             WebRequest request) {
        ErrorCode code = ErrorCode.fromStatus(statusCode);
        if (statusCode.is5xxServerError()) {
            log.error("Framework error on {}", path(request), ex);
        } else {
            log.debug("Framework client error {} on {}: {}", statusCode.value(), path(request), ex.getClass().getSimpleName());
        }
        return response(code, code.defaultMessage(), headers, statusCode, request);
    }

    // ---- helpers --------------------------------------------------------------------------

    private ResponseEntity<Object> validationResponse(List<ApiFieldError> errors,
                                                      HttpHeaders headers,
                                                      HttpStatusCode status,
                                                      WebRequest request) {
        ErrorCode code = ErrorCode.VALIDATION_ERROR;
        return new ResponseEntity<>(
                body(status.value(), code, code.defaultMessage(), path(request), errors), headers, status);
    }

    private ResponseEntity<Object> response(ErrorCode code,
                                            String message,
                                            HttpHeaders headers,
                                            HttpStatusCode status,
                                            WebRequest request) {
        return new ResponseEntity<>(body(status.value(), code, message, path(request), List.of()), headers, status);
    }

    private ApiErrorResponse body(int status, ErrorCode code, String message, String path, List<ApiFieldError> errors) {
        return new ApiErrorResponse(Instant.now(clock), status, code.name(), message, path, errors);
    }

    private static String path(WebRequest request) {
        return request instanceof ServletWebRequest servletRequest
                ? servletRequest.getRequest().getRequestURI()
                : null;
    }
}
