package com.talentOS.talentos.common.exception;

/**
 * Base class for expected, client-facing errors raised by business code.
 * The message IS returned to the client, so it must never contain secrets,
 * internal identifiers of other tenants, SQL or stack details.
 */
public class ApiException extends RuntimeException {

    private final ErrorCode errorCode;

    public ApiException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ApiException(ErrorCode errorCode) {
        this(errorCode, errorCode.defaultMessage());
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
