package com.talentOS.talentos.common.exception;

/**
 * The request is well-formed but violates a domain rule (e.g. an invalid state transition).
 * Maps to 422 Unprocessable Content.
 */
public class BusinessRuleException extends ApiException {

    public BusinessRuleException(String message) {
        super(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }
}
