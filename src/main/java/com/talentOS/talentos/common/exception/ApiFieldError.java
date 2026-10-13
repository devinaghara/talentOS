package com.talentOS.talentos.common.exception;

/**
 * A single validation problem. Deliberately has no "rejectedValue":
 * echoing input back could leak passwords or other sensitive data.
 */
public record ApiFieldError(String field, String message) {
}
