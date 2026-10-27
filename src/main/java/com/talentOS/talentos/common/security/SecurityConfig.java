package com.talentOS.talentos.common.security;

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
 * The single place that decides which requests need authentication and which roles.
 * Default stance: deny. Anything not explicitly opened requires a valid access token.
 *
 * <p>Role rules are URL-based for now; Milestone 5 moves fine-grained permissions to @PreAuthorize.
 */
@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(CorsProperties.class)
public class SecurityConfig {

    private static final String[] ORG_ROLES = {"ORG_ADMIN", "RECRUITER", "HIRING_MANAGER", "INTERVIEWER"};

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   AuthenticatedUserConverter authenticatedUserConverter,
                                                   SecurityErrorHandler securityErrorHandler) throws Exception {
        http
                // Stateless JWT API: no server-side session, no cookies → CSRF protection is not applicable.
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .cors(cors -> {}) // uses the CorsConfigurationSource bean below

                .authorizeHttpRequests(auth -> auth
                        // Public: authentication endpoints (they authenticate via credentials / refresh token in the body)
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/auth/register", "/api/v1/auth/login",
                                "/api/v1/auth/refresh", "/api/v1/auth/logout").permitAll()
                        // Public: health, API docs, and the error page (so a 500 isn't turned into a 401)
                        .requestMatchers("/api/v1/health", "/actuator/health/**", "/actuator/info", "/error").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()

                        // Platform administration of tenants
                        .requestMatchers("/api/v1/organizations/**").hasRole("SUPER_ADMIN")

                        // Users of my organization: any member can read, only ORG_ADMIN can change
                        .requestMatchers(HttpMethod.GET, "/api/v1/users/**").hasAnyRole(ORG_ROLES)
                        .requestMatchers("/api/v1/users/**").hasRole("ORG_ADMIN")

                        // Everything else (including unknown URLs): must be authenticated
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
        config.setAllowCredentials(false); // tokens travel in headers, not cookies
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
