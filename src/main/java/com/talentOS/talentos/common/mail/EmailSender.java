package com.talentOS.talentos.common.mail;

/**
 * Port for outgoing email. Business code depends on this interface only, so the transport can change
 * (SMTP today, a provider API such as SES/SendGrid in Milestone 22, an in-memory fake in tests)
 * without touching any service.
 */
public interface EmailSender {

    /** Throws {@link EmailDeliveryException} if the message could not be handed to the mail server. */
    void send(EmailMessage message);
}
