package com.minduel.config;

import com.minduel.common.context.CorrelationIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Bridges authenticated servlet request state into each bounded-context actor contract. */
@Configuration(proxyBeanMethods = false)
class ActorContextConfig {
    private static UUID correlation(Optional<String> supplied, HttpServletRequest request) {
        String value =
                supplied.orElseGet(() -> String.valueOf(request.getAttribute(CorrelationIdFilter.REQUEST_ATTRIBUTE)));
        return UUID.fromString(value);
    }

    private static Optional<UUID> account(HttpServletRequest request) {
        Object value = request.getAttribute(AccessTokenAuthenticationFilter.PRINCIPAL_ATTRIBUTE);
        return value instanceof AuthenticatedPrincipal principal
                ? Optional.of(principal.accountId())
                : Optional.empty();
    }

    @Bean
    com.minduel.assessment.application.ActorContextResolver assessmentActors(HttpServletRequest request) {
        return id -> new com.minduel.assessment.application.ActorContext(
                correlation(id, request), account(request), request.getRemoteAddr());
    }

    @Bean
    com.minduel.battle.application.ActorContextResolver battleActors(HttpServletRequest request) {
        return id -> new com.minduel.battle.application.ActorContext(
                correlation(id, request), account(request), request.getRemoteAddr());
    }

    @Bean
    com.minduel.catalogue.application.ActorContextResolver catalogueActors(HttpServletRequest request) {
        return id -> new com.minduel.catalogue.application.ActorContext(
                correlation(id, request), account(request), request.getRemoteAddr());
    }

    @Bean
    com.minduel.consent.application.ActorContextResolver consentActors(HttpServletRequest request) {
        return id -> new com.minduel.consent.application.ActorContext(
                correlation(id, request), account(request), request.getRemoteAddr());
    }

    @Bean
    com.minduel.matchmaking.application.ActorContextResolver matchmakingActors(HttpServletRequest request) {
        return id -> new com.minduel.matchmaking.application.ActorContext(
                correlation(id, request), account(request), request.getRemoteAddr());
    }

    @Bean
    com.minduel.notification.application.ActorContextResolver notificationActors(HttpServletRequest request) {
        return id -> new com.minduel.notification.application.ActorContext(
                correlation(id, request), account(request), request.getRemoteAddr());
    }

    @Bean
    com.minduel.privacy.application.ActorContextResolver privacyActors(HttpServletRequest request) {
        return id -> new com.minduel.privacy.application.ActorContext(
                correlation(id, request), account(request), request.getRemoteAddr());
    }

    @Bean
    com.minduel.profile.application.ActorContextResolver profileActors(HttpServletRequest request) {
        return id -> new com.minduel.profile.application.ActorContext(
                correlation(id, request), account(request), request.getRemoteAddr());
    }

    @Bean
    com.minduel.safety.application.ActorContextResolver safetyActors(HttpServletRequest request) {
        return id -> new com.minduel.safety.application.ActorContext(
                correlation(id, request), account(request), request.getRemoteAddr());
    }
}
