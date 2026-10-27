package com.talentOS.talentos.user.entity;

/** ACTIVE users can log in. DISABLED users cannot, and all their refresh tokens are revoked. */
public enum UserStatus {
    ACTIVE,
    DISABLED
}
