package com.talentOS.talentos.audit.entity;

import java.util.UUID;

/** What an audit entry is about. A type name plus an id, deliberately not a foreign key. */
public record AuditTarget(String type, UUID id) {

    public static AuditTarget user(UUID id) {
        return new AuditTarget("USER", id);
    }

    public static AuditTarget organization(UUID id) {
        return new AuditTarget("ORGANIZATION", id);
    }
}
