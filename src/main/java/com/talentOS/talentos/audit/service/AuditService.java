package com.talentOS.talentos.audit.service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.talentOS.talentos.audit.dto.AuditLogResponse;
import com.talentOS.talentos.audit.entity.AuditAction;
import com.talentOS.talentos.audit.entity.AuditLog;
import com.talentOS.talentos.audit.entity.AuditTarget;
import com.talentOS.talentos.audit.repository.AuditLogRepository;
import com.talentOS.talentos.common.exception.ApiException;
import com.talentOS.talentos.common.exception.ErrorCode;
import com.talentOS.talentos.common.response.PageResponse;
import com.talentOS.talentos.common.security.AuthenticatedUser;

/**
 * Writes and reads the audit trail.
 *
 * <p>Two write strategies, chosen by what must happen if the surrounding work fails:
 * <ul>
 *   <li>{@link #record}: {@code MANDATORY}, joins the caller's transaction. The entry commits or rolls
 *       back TOGETHER with the action it describes, so the trail never claims something that did not
 *       happen. Calling it outside a transaction is a programming error and fails immediately.</li>
 *   <li>{@link #recordFailure}: {@code REQUIRES_NEW}, suspends the caller's transaction and commits its
 *       own. Used for failed actions (a failed login), whose surrounding transaction is about to roll back.</li>
 * </ul>
 */
@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;
    private final Clock clock;

    public AuditService(AuditLogRepository auditLogRepository, Clock clock) {
        this.auditLogRepository = auditLogRepository;
        this.clock = clock;
    }

    /** Records a successful action, performed by the currently authenticated user. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AuditAction action, UUID organizationId, AuditTarget target, String details) {
        recordAs(currentActorId(), action, organizationId, target, details);
    }

    /** Same as {@link #record}, with an explicit actor (e.g. at login, before anyone is authenticated). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordAs(UUID actorUserId, AuditAction action, UUID organizationId, AuditTarget target, String details) {
        auditLogRepository.save(new AuditLog(Instant.now(clock), organizationId, actorUserId, action, target, details));
    }

    /**
     * Records a failure in its own, independent transaction so it survives the caller's rollback.
     * Note: while this runs the caller's transaction is suspended but still holds its connection, so
     * this briefly needs a SECOND pooled connection. Fine for rare events, not for hot paths.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(UUID actorUserId, AuditAction action, UUID organizationId, AuditTarget target, String details) {
        auditLogRepository.save(new AuditLog(Instant.now(clock), organizationId, actorUserId, action, target, details));
    }

    /**
     * The caller's own organization only. Explicit scoping (this entity is not @TenantId-filtered):
     * the organization comes from the token, never from the request.
     */
    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> list(AuthenticatedUser actor, AuditAction action, Pageable pageable) {
        if (actor.organizationId() == null) {
            throw new ApiException(ErrorCode.FORBIDDEN, "This operation requires an organization member");
        }
        for (Sort.Order order : pageable.getSort()) {
            if (!"occurredAt".equals(order.getProperty())) {
                throw new ApiException(ErrorCode.INVALID_PARAMETER, "Audit logs can only be sorted by 'occurredAt'");
            }
        }
        Page<AuditLog> page = action == null
                ? auditLogRepository.findAllByOrganizationId(actor.organizationId(), pageable)
                : auditLogRepository.findAllByOrganizationIdAndAction(actor.organizationId(), action, pageable);
        return PageResponse.from(page.map(AuditLogResponse::from));
    }

    private static UUID currentActorId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser user
                ? user.userId()
                : null;
    }
}
