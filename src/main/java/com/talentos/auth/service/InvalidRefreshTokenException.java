package com.talentos.auth.service;

import com.talentos.common.exception.ApiException;
import com.talentos.common.exception.ErrorCode;

/** Unknown, expired, revoked or reused refresh token. Always the same message: never say which. */
public class InvalidRefreshTokenException extends ApiException {

    public InvalidRefreshTokenException() {
        super(ErrorCode.UNAUTHORIZED, "Invalid or expired refresh token");
    }
}
