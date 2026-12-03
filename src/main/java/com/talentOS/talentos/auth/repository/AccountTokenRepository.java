package com.talentOS.talentos.auth.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.talentOS.talentos.auth.entity.AccountToken;
import com.talentOS.talentos.auth.entity.AccountTokenPurpose;

public interface AccountTokenRepository extends JpaRepository<AccountToken, UUID> {

    /**
     * SELECT ... FOR UPDATE: two simultaneous clicks on the same reset link are serialized; the second one
     * waits, then sees the token as used. Without the lock both could pass the "unused" check.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from AccountToken t where t.tokenHash = :tokenHash")
    Optional<AccountToken> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    /** Cooldown check: was a link of this kind already issued to this user recently? */
    boolean existsByUserIdAndPurposeAndCreatedAtAfter(UUID userId, AccountTokenPurpose purpose, Instant after);

    /**
     * Only the newest link of a kind may work: older unused ones are retired. Bulk UPDATE (one statement).
     *
     * <p>No clearAutomatically here (unlike the refresh-token bulk updates): callers keep using the User entity
     * afterwards, and clearing the persistence context would detach it. flushAutomatically writes pending
     * changes first, so the UPDATE sees them.
     */
    @Modifying(flushAutomatically = true)
    @Query("update AccountToken t set t.usedAt = :now, t.updatedAt = :now "
            + "where t.user.id = :userId and t.purpose = :purpose and t.usedAt is null")
    int retireUnused(@Param("userId") UUID userId, @Param("purpose") AccountTokenPurpose purpose,
                     @Param("now") Instant now);
}
