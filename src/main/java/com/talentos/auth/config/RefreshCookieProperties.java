package com.talentos.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code talentos.security.refresh-cookie.*}: how the refresh-token cookie is sent.
 *
 * @param secure send the cookie over HTTPS only. True by default and in production; the dev profile
 *               turns it off so Postman/newman over plain http://localhost keep it in their cookie jar.
 */
@ConfigurationProperties(prefix = "talentos.security.refresh-cookie")
public record RefreshCookieProperties(Boolean secure) {

    public RefreshCookieProperties {
        secure = secure == null || secure;
    }
}
