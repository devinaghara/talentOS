package com.talentOS.talentos.auth.entity;

/**
 * What an emailed link may do. A token is only ever accepted for its own purpose: a verification link
 * can never be used to reset a password.
 */
public enum AccountTokenPurpose {
    EMAIL_VERIFICATION,
    PASSWORD_RESET
}
