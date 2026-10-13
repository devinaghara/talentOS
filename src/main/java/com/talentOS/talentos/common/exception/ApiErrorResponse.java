package com.talentOS.talentos.common.exception;

import java.time.Instant;
import java.util.List;

/**
 * The single error body shape returned by every TalentOS API endpoint.
 * {@code errors} is always present (empty when not a validation error) so clients
 * can rely on a consistent shape.
 */
public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String code,
        String message,
        String path,
        List<ApiFieldError> errors
) {
}
