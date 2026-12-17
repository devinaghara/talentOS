package com.talentos.common.security;

import java.util.List;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Layer 1 of authorization (URL level): decides only PUBLIC vs AUTHENTICATED.
 * Default stance: deny. Anything not explicitly opened requires a valid access token.
 *
 * <p>Layer 2 (method level) decides WHAT an authenticated caller may do: every endpoint declares
 * {@code @RequiresPermission(...)}, checked by method security (MethodSecurityConfig).
 * Roles are deliberately not mentioned here any more; EndpointAuthorizationCoverageTest fails
 * the build if an /api endpoint has neither a permission nor an explicit exemption.
 */
@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(CorsProperties.class)
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   RolePermissionResolver rolePermissionResolver,
                                                   SecurityErrorHandler securityErrorHandler) throws Exception {
        AuthenticatedUserConverter authenticatedUserConverter = new AuthenticatedUserConverter(rolePermissionResolver);
        http
                // Stateless JWT API: no server-side session. The only cookie is the refresh token, read only by
                // /auth/refresh and /auth/logout; it is SameSite=Strict, so a cross-site request never carries it
                // (that is the CSRF protection there). Every other endpoint needs a Bearer header a forged form can't add.
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .cors(cors -> {}) // uses the CorsConfigurationSource bean below

                .authorizeHttpRequests(auth -> auth
                        // Public: authentication endpoints (they authenticate via credentials / the refresh-token cookie)
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/auth/register", "/api/v1/auth/login",
                                "/api/v1/auth/refresh", "/api/v1/auth/logout",
                                // emailed-link flows: the token in the body (or the 202-for-everyone rule) is the protection
                                "/api/v1/auth/verify-email", "/api/v1/auth/verify-email/resend",
                                "/api/v1/auth/password-reset", "/api/v1/auth/password-reset/confirm").permitAll()
                        // Public: health, API docs, and the error page (so a 500 isn't turned into a 401)
                        .requestMatchers("/api/v1/health", "/actuator/health/**", "/actuator/info", "/error").permitAll()
                        .requestMatchers("/v3/api-docs", "/v3/api-docs/**", "/v3/api-docs.yaml", "/swagger-ui/**", "/swagger-ui.html").permitAll()

                        // Everything else (including unknown URLs): must be authenticated.
                        // What the caller may do is decided per endpoint by @RequiresPermission.
                        .anyRequest().authenticated())

                // Validate "Authorization: Bearer <jwt>" on every request
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(authenticatedUserConverter))
                        .authenticationEntryPoint(securityErrorHandler)
                        .accessDeniedHandler(securityErrorHandler))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(securityErrorHandler)
                        .accessDeniedHandler(securityErrorHandler));

        return http.build();    
    }

    /** Which browser origins may call the API. Postman/curl ignore CORS; only browsers enforce it. */
    @Bean
    public CorsConfigurationSource corsConfigurationSource(CorsProperties corsProperties) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(corsProperties.allowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE));
        config.setExposedHeaders(List.of(HttpHeaders.LOCATION));
        // No cross-origin cookies: the web app is served from the API's own site (dev: Angular proxy), so the
        // refresh cookie is same-origin. Other origins can still call the API with Bearer tokens.
        config.setAllowCredentials(false);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
