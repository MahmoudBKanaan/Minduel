package com.minduel.config;

import com.fasterxml.jackson.databind.ObjectMapper;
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
    @Order(1)
    SecurityFilterChain adminSecurity(
            HttpSecurity http,
            AccessTokenAuthenticationFilter tokens,
            AuthenticationEntryPoint authenticationEntryPoint,
            AccessDeniedHandler accessDeniedHandler)
            throws Exception {
        return baseline(http, tokens, authenticationEntryPoint, accessDeniedHandler)
                .securityMatcher("/admin/**")
                .authorizeHttpRequests(authorize -> authorize.anyRequest().hasAnyRole(ADMIN_ROLES))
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
        return baseline(http, tokens, authenticationEntryPoint, accessDeniedHandler)
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(EndpointRequest.to("health", "prometheus"))
                        .permitAll()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/v1/auth/provider",
                                "/v1/auth/magic-link",
                                "/v1/auth/magic-link/redeem",
                                "/v1/auth/refresh")
                        .permitAll()
                        .requestMatchers(
                                "/error",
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
            AccessTokenAuthenticationFilter tokens,
            AuthenticationEntryPoint authenticationEntryPoint,
            AccessDeniedHandler accessDeniedHandler)
            throws Exception {
        return http.csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .formLogin(login -> login.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .addFilterBefore(tokens, UsernamePasswordAuthenticationFilter.class);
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
