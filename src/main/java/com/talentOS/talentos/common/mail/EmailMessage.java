package com.talentOS.talentos.common.mail;

/**
 * One plain-text email. The body can contain single-use links (secrets), so toString() never prints it.
 */
public record EmailMessage(String to, String subject, String body) {

    @Override
    public String toString() {
        return "EmailMessage[subject=%s, to=***, body=***]".formatted(subject);
    }
}
