package com.talentOS.talentos.common.mail;

import jakarta.validation.constraints.NotBlank;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Typed view of {@code talentos.mail.*}. (The SMTP connection itself is Spring Boot's {@code spring.mail.*}.)
 *
 * @param from        sender shown to the recipient, e.g. {@code TalentOS <no-reply@talentos.app>}
 * @param linkBaseUrl where links in emails point: the web app (Angular), which shows a page and calls the API.
 *                    Links never point at the API directly (see AccountEmailListener).
 */
@Validated
@ConfigurationProperties(prefix = "talentos.mail")
public record MailProperties(@NotBlank String from, @NotBlank String linkBaseUrl) {

    /** "http://localhost:4200/" → "http://localhost:4200", so links never contain "//verify-email". */
    public String link(String path, String token) {
        String base = linkBaseUrl.endsWith("/") ? linkBaseUrl.substring(0, linkBaseUrl.length() - 1) : linkBaseUrl;
        return base + path + "?token=" + token;
    }
}
