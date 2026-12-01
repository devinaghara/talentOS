package com.talentOS.talentos.audit.dto;

import java.time.Instant;
import java.util.UUID;

import com.talentOS.talentos.audit.entity.AuditAction;
import com.talentOS.talentos.audit.entity.AuditLog;
import com.talentOS.talentos.audit.entity.AuditOutcome;

public record AuditLogResponse(
        UUID id,
        Instant occurredAt,
        AuditAction action,
        AuditOutcome outcome,
        UUID actorUserId,
        String targetType,
        UUID targetId,
        String details
) {

    public static AuditLogResponse from(AuditLog log) {
        return new AuditLogResponse(log.getId(), log.getOccurredAt(), log.getAction(), log.getOutcome(),
                log.getActorUserId(), log.getTargetType(), log.getTargetId(), log.getDetails());
    }
}
