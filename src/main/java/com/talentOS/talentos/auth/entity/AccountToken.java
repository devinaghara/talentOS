package com.talentOS.talentos.auth.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import com.talentOS.talentos.common.persistence.BaseEntity;
import com.talentOS.talentos.user.entity.User;

/**
 * A single-use secret sent by email (verification or password-reset link).
 *
 * <p>Same storage rule as refresh tokens: only the SHA-256 hash is stored, so someone who can read the
 * database (backup, SQL injection, support tool) still cannot reset anyone's password.
 * A token is valid while: not used, not expired, and presented for its own purpose.
 */
@Entity
@Table(
        name = "account_tokens",
        uniqueConstraints = @UniqueConstraint(name = "uk_account_tokens_token_hash", columnNames = "token_hash"),
        indexes = @Index(name = "idx_account_tokens_user_purpose", columnList = "user_id, purpose"))
public class AccountToken extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_account_tokens_user"))
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "purpose", nullable = false, length = 30, updatable = false)
    private AccountTokenPurpose purpose;

    @Column(name = "token_hash", nullable = false, length = 64, updatable = false)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    /** Set when the link is used OR superseded by a newer link: either way it can never work again. */
    @Column(name = "used_at")
    private Instant usedAt;

    protected AccountToken() {
        // for JPA
    }

    public AccountToken(User user, AccountTokenPurpose purpose, String tokenHash, Instant expiresAt) {
        this.user = user;
        this.purpose = purpose;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
    }

    public boolean isUsable(AccountTokenPurpose expectedPurpose, Instant now) {
        return purpose == expectedPurpose && usedAt == null && now.isBefore(expiresAt);
    }

    public void markUsed(Instant now) {
        this.usedAt = now;
    }

    public User getUser() {
        return user;
    }

    public AccountTokenPurpose getPurpose() {
        return purpose;
    }
}
