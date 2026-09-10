package com.minduel.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.administration.security.AdminSessionService;
import com.minduel.common.context.CorrelationIdFilter;
import com.minduel.identity.application.port.SessionCredentialIssuer;
import com.minduel.identity.infrastructure.token.AccessTokenService;
import com.minduel.identity.infrastructure.token.RefreshTokenService;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/** Separate fail-closed participant and administrator HTTP security boundaries. */
@Configuration(proxyBeanMethods = false)
public class SecurityConfig {
    private static final String[] ADMIN_ROLES = {
        "CONTENT_EDITOR", "CONTENT_REVIEWER", "MODERATOR", "TRUST_SAFETY_LEAD",
        "PRIVACY_OPERATOR", "SUPPORT_AGENT", "SYSTEM_ADMINISTRATOR", "SECURITY_AUDITOR"
    };

    @Bean
    AccessTokenService accessTokenService(RuntimeProperties.Authentication authentication, java.time.Clock clock) {
        return new AccessTokenService(
                authentication.signingKey().getBytes(StandardCharsets.UTF_8),
                authentication.issuer(),
                authentication.audience(),
                authentication.accessTokenTtl(),
                clock);
    }

    @Bean
    RefreshTokenService refreshTokenService(RuntimeProperties.Authentication authentication) {
        return new RefreshTokenService(
                IdentityRuntimeConfig.decodeKey(authentication.refreshHmacKey(), "refresh-hmac-key"));
    }

    @Bean
    SessionCredentialIssuer sessionCredentialIssuer(
            AccessTokenService accessTokens, RefreshTokenService refreshTokens) {
        return (accountId, sessionId, now) -> {
            var access = accessTokens.issue(accountId, sessionId, now);
            var refresh = refreshTokens.generate();
            return new SessionCredentialIssuer.IssuedCredentials(
                    access.token(), access.expiresAt(), refresh.token(), refresh.hash());
        };
    }

    @Bean
    AccessTokenAuthenticationFilter accessTokenAuthenticationFilter(
            AccessTokenService tokens,
            com.minduel.identity.domain.AccountRepository accounts,
            com.minduel.identity.domain.SessionRepository sessions,
            java.time.Clock clock) {
        return new AccessTokenAuthenticationFilter(tokens, accounts, sessions, clock);
    }

    @Bean
    FilterRegistrationBean<AccessTokenAuthenticationFilter> disableContainerRegistration(
            AccessTokenAuthenticationFilter filter) {
        FilterRegistrationBean<AccessTokenAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    AdminSessionAuthenticationFilter adminSessionAuthenticationFilter(AdminSessionService sessions) {
        return new AdminSessionAuthenticationFilter(sessions);
    }

    @Bean
    AdminStepUpFilter adminStepUpFilter(java.time.Clock clock, ObjectMapper mapper) {
        return new AdminStepUpFilter(clock, mapper);
    }

    @Bean
    FilterRegistrationBean<AdminSessionAuthenticationFilter> disableAdminContainerRegistration(
            AdminSessionAuthenticationFilter filter) {
        FilterRegistrationBean<AdminSessionAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    FilterRegistrationBean<AdminStepUpFilter> disableStepUpContainerRegistration(AdminStepUpFilter filter) {
        FilterRegistrationBean<AdminStepUpFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    @Order(1)
    SecurityFilterChain adminSecurity(
            HttpSecurity http,
            AdminSessionAuthenticationFilter adminSessions,
            AdminStepUpFilter stepUp,
            AuthenticationEntryPoint authenticationEntryPoint,
            AccessDeniedHandler accessDeniedHandler)
            throws Exception {
        return baseline(http, authenticationEntryPoint, accessDeniedHandler)
                .securityMatcher("/admin/v1/**")
                .addFilterBefore(adminSessions, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(stepUp, AdminSessionAuthenticationFilter.class)
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.POST, "/admin/v1/auth/local")
                        .permitAll()
                        .requestMatchers("/admin/v1/auth/**", "/admin/v1/sessions/**")
                        .hasAnyRole(ADMIN_ROLES)
                        .requestMatchers(HttpMethod.POST, "/admin/v1/content/releases/*/approve")
                        .hasRole("CONTENT_REVIEWER")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/admin/v1/content/*/*/approve",
                                "/admin/v1/content/*/*/activate",
                                "/admin/v1/content/*/*/suspend",
                                "/admin/v1/content/*/*/retire")
                        .hasRole("CONTENT_REVIEWER")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/admin/v1/content/competitions/drafts",
                                "/admin/v1/content/questions/drafts",
                                "/admin/v1/content/*/*/review")
                        .hasRole("CONTENT_EDITOR")
                        .requestMatchers(HttpMethod.PUT, "/admin/v1/content/**")
                        .hasRole("CONTENT_EDITOR")
                        .requestMatchers(HttpMethod.POST, "/admin/v1/content/releases")
                        .hasRole("CONTENT_EDITOR")
                        .requestMatchers("/admin/v1/content/**")
                        .hasAnyRole("CONTENT_EDITOR", "CONTENT_REVIEWER")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/admin/v1/moderation/cases/*/sanctions",
                                "/admin/v1/moderation/appeals/*/decision")
                        .hasRole("TRUST_SAFETY_LEAD")
                        .requestMatchers("/admin/v1/moderation/**")
                        .hasAnyRole("MODERATOR", "TRUST_SAFETY_LEAD")
                        .requestMatchers("/admin/v1/privacy/**")
                        .hasRole("PRIVACY_OPERATOR")
                        .requestMatchers("/admin/v1/support/**")
                        .hasAnyRole("SUPPORT_AGENT", "SYSTEM_ADMINISTRATOR")
                        .requestMatchers(HttpMethod.PATCH, "/admin/v1/configuration", "/admin/v1/configuration/**")
                        .hasRole("SYSTEM_ADMINISTRATOR")
                        .requestMatchers(HttpMethod.PUT, "/admin/v1/configuration/**")
                        .hasRole("SYSTEM_ADMINISTRATOR")
                        .requestMatchers(HttpMethod.POST, "/admin/v1/operations/admissions")
                        .hasRole("SYSTEM_ADMINISTRATOR")
                        .requestMatchers("/admin/v1/configuration/**", "/admin/v1/operations/**")
                        .hasAnyRole("SYSTEM_ADMINISTRATOR", "SECURITY_AUDITOR")
                        .requestMatchers(HttpMethod.POST, "/admin/v1/access-reviews", "/admin/v1/release-evidence")
                        .hasRole("SECURITY_AUDITOR")
                        .requestMatchers(
                                "/admin/v1/audit/**", "/admin/v1/access-reviews/**", "/admin/v1/release-evidence/**")
                        .hasAnyRole("SECURITY_AUDITOR", "SYSTEM_ADMINISTRATOR")
                        .anyRequest()
                        .denyAll())
                .build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain participantSecurity(
            HttpSecurity http,
            AccessTokenAuthenticationFilter tokens,
            AuthenticationEntryPoint authenticationEntryPoint,
            AccessDeniedHandler accessDeniedHandler)
            throws Exception {
        return baseline(http, authenticationEntryPoint, accessDeniedHandler)
                .addFilterBefore(tokens, UsernamePasswordAuthenticationFilter.class)
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(EndpointRequest.to("health", "prometheus"))
                        .permitAll()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/internal/livekit/webhook",
                                "/v1/auth/provider",
                                "/v1/auth/magic-link",
                                "/v1/auth/magic-link/redeem",
                                "/v1/auth/refresh",
                                "/v1/auth/email-code",
                                "/v1/auth/register",
                                "/v1/auth/password/login",
                                "/v1/auth/password/reset")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/v1/auth/local/magic-link-token")
                        .permitAll()
                        .requestMatchers(
                                "/error",
                                "/v1/status",
                                "/v1/policies",
                                "/v1/policies/**",
                                "/actuator/health/**",
                                "/actuator/prometheus",
                                "/actuator/prometheus/**")
                        .permitAll()
                        .requestMatchers("/actuator/**")
                        .denyAll()
                        .requestMatchers("/ws/**", "/v1/**")
                        .authenticated()
                        .anyRequest()
                        .denyAll())
                .build();
    }

    private static HttpSecurity baseline(
            HttpSecurity http,
            AuthenticationEntryPoint authenticationEntryPoint,
            AccessDeniedHandler accessDeniedHandler)
            throws Exception {
        // CSRF is disabled only because both independent chains are stateless and accept
        // credentials exclusively from the Authorization header; neither issues auth cookies.
        return http.csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .formLogin(login -> login.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler));
    }

    @Bean
    AuthenticationEntryPoint authenticationEntryPoint(ObjectMapper mapper) {
        return (request, response, exception) -> writeProblem(mapper, response, 401, "AUTH_REQUIRED");
    }

    @Bean
    AccessDeniedHandler accessDeniedHandler(ObjectMapper mapper) {
        return (request, response, exception) -> writeProblem(mapper, response, 403, "OBJECT_FORBIDDEN");
    }

    private static void writeProblem(
            ObjectMapper mapper, jakarta.servlet.http.HttpServletResponse response, int status, String code)
            throws java.io.IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        String correlationId = CorrelationIdFilter.currentFromMdc();
        mapper.writeValue(
                response.getOutputStream(),
                Map.of(
                        "type",
                        "about:blank",
                        "title",
                        status == 401 ? "Authentication required" : "Forbidden",
                        "status",
                        status,
                        "code",
                        code,
                        "correlationId",
                        correlationId == null ? "unavailable" : correlationId));
    }
}
