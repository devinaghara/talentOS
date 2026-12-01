package com.talentOS.talentos.common.persistence;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Identifies WHICH database constraint a write violated.
 *
 * <p>Catching every DataIntegrityViolationException and answering "already exists" is a classic bug:
 * a broken foreign key, a NOT NULL column or a tenant mismatch would all be reported as a duplicate.
 * Only the named unique constraint should become a 409; anything else must stay an unexpected error.
 */
public final class ConstraintViolations {

    private ConstraintViolations() {
    }

    public static boolean isViolationOf(DataIntegrityViolationException ex, String constraintName) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation) {
                return constraintName.equalsIgnoreCase(violation.getConstraintName());
            }
        }
        return false;
    }
}
