package com.talentOS.talentos.common.mail;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Sends through SMTP with Spring's {@link JavaMailSender}, which Spring Boot configures from {@code spring.mail.*}
 * (host, port, credentials, STARTTLS). Works with Mailpit locally, Gmail/Outlook SMTP, or any provider's SMTP relay.
 */
@Component
@EnableConfigurationProperties(MailProperties.class)
public class SmtpEmailSender implements EmailSender {

    private final JavaMailSender mailSender;
    private final MailProperties properties;

    public SmtpEmailSender(JavaMailSender mailSender, MailProperties properties) {
        this.mailSender = mailSender;
        this.properties = properties;
    }

    @Override
    public void send(EmailMessage message) {
        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setFrom(properties.from());
        mail.setTo(message.to());
        mail.setSubject(message.subject());
        mail.setText(message.body());
        try {
            mailSender.send(mail);
        } catch (MailException ex) {
            // The exception message may contain the recipient; callers log only our own message.
            throw new EmailDeliveryException("SMTP delivery failed: " + ex.getClass().getSimpleName(), ex);
        }
    }
}
