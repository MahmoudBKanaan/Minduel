package com.minduel.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.administration.application.PrivilegedAuditService;
import com.minduel.administration.application.audit.AdminAuditWorkflowService;
import com.minduel.administration.application.configuration.AdminConfigurationWorkflowService;
import com.minduel.administration.application.content.AdminContentWorkflowService;
import com.minduel.administration.application.moderation.AdminModerationWorkflowService;
import com.minduel.administration.application.operations.AdminAccessReviewService;
import com.minduel.administration.application.operations.AdminOperationalHealthProbe;
import com.minduel.administration.application.operations.AdminOperationsWorkflowService;
import com.minduel.administration.application.operations.AdminReleaseEvidenceService;
import com.minduel.administration.application.privacy.AdminPrivacyWorkflowService;
import com.minduel.administration.application.support.AdminSupportWorkflowService;
import com.minduel.administration.infrastructure.persistence.SpringDataAdminIdentityRepository;
import com.minduel.administration.infrastructure.persistence.SpringDataAdminSessionRepository;
import com.minduel.administration.security.AdminAuthorizationService;
import com.minduel.administration.security.AdminIdentityAssertionVerifier;
import com.minduel.administration.security.AdminSessionService;
import com.minduel.common.feature.FeatureGateService;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

@Configuration(proxyBeanMethods = false)
class AdminRuntimeConfig {
    @Bean
    AdminAuthorizationService adminAuthorizationService() {
        return new AdminAuthorizationService();
    }

    @Bean
    PrivilegedAuditService privilegedAuditService(NamedParameterJdbcTemplate jdbc, ObjectMapper mapper, Clock clock) {
        return new PrivilegedAuditService(jdbc, mapper, clock);
    }

    @Bean
    AdminContentWorkflowService adminContentWorkflowService(
            NamedParameterJdbcTemplate jdbc,
            AdminAuthorizationService authorization,
            PrivilegedAuditService audit,
            ObjectMapper mapper,
            Clock clock) {
        return new AdminContentWorkflowService(jdbc, authorization, audit, mapper, clock);
    }

    @Bean
    AdminModerationWorkflowService adminModerationWorkflowService(
            NamedParameterJdbcTemplate jdbc,
            AdminAuthorizationService authorization,
            PrivilegedAuditService audit,
            ObjectMapper mapper,
            Clock clock) {
        return new AdminModerationWorkflowService(jdbc, authorization, audit, mapper, clock);
    }

    @Bean
    AdminPrivacyWorkflowService adminPrivacyWorkflowService(
            NamedParameterJdbcTemplate jdbc,
            AdminAuthorizationService authorization,
            PrivilegedAuditService audit,
            ObjectMapper mapper,
            Clock clock) {
        return new AdminPrivacyWorkflowService(jdbc, authorization, audit, mapper, clock);
    }

    @Bean
    AdminSupportWorkflowService adminSupportWorkflowService(
            NamedParameterJdbcTemplate jdbc,
            AdminAuthorizationService authorization,
            PrivilegedAuditService audit,
            Clock clock) {
        return new AdminSupportWorkflowService(jdbc, authorization, audit, clock);
    }

    @Bean
    AdminConfigurationWorkflowService adminConfigurationWorkflowService(
            NamedParameterJdbcTemplate jdbc,
            AdminAuthorizationService authorization,
            PrivilegedAuditService audit,
            ObjectMapper mapper,
            Clock clock,
            FeatureGateService featureGates) {
        return new AdminConfigurationWorkflowService(jdbc, authorization, audit, mapper, clock, featureGates);
    }

    @Bean
    AdminOperationalHealthProbe adminOperationalHealthProbe(
            NamedParameterJdbcTemplate jdbc, StringRedisTemplate redis) {
        return () -> {
            Map<String, Object> result = new LinkedHashMap<>();
            try {
                Integer value = jdbc.queryForObject("SELECT 1", Map.of(), Integer.class);
                result.put("postgresHealthy", Integer.valueOf(1).equals(value));
            } catch (RuntimeException exception) {
                result.put("postgresHealthy", false);
            }
            try (var connection = redis.getRequiredConnectionFactory().getConnection()) {
                result.put("redisHealthy", "PONG".equalsIgnoreCase(connection.ping()));
                Long queued = redis.opsForSet().size("queue-accounts");
                result.put("queueMembershipCount", queued == null ? 0L : queued);
            } catch (RuntimeException exception) {
                result.put("redisHealthy", false);
                result.put("queueMembershipCount", 0L);
            }
            result.put("backendHealthy", true);
            return result;
        };
    }

    @Bean
    AdminOperationsWorkflowService adminOperationsWorkflowService(
            NamedParameterJdbcTemplate jdbc,
            AdminAuthorizationService authorization,
            PrivilegedAuditService audit,
            AdminOperationalHealthProbe healthProbe,
            Clock clock) {
        return new AdminOperationsWorkflowService(jdbc, authorization, audit, healthProbe, clock);
    }

    @Bean
    AdminAuditWorkflowService adminAuditWorkflowService(
            NamedParameterJdbcTemplate jdbc,
            AdminAuthorizationService authorization,
            PrivilegedAuditService audit,
            ObjectMapper mapper) {
        return new AdminAuditWorkflowService(jdbc, authorization, audit, mapper);
    }

    @Bean
    AdminReleaseEvidenceService adminReleaseEvidenceService(
            NamedParameterJdbcTemplate jdbc,
            AdminAuthorizationService authorization,
            PrivilegedAuditService audit,
            Clock clock) {
        return new AdminReleaseEvidenceService(jdbc, authorization, audit, clock);
    }

    @Bean
    AdminAccessReviewService adminAccessReviewService(
            NamedParameterJdbcTemplate jdbc,
            AdminAuthorizationService authorization,
            PrivilegedAuditService audit,
            Clock clock) {
        return new AdminAccessReviewService(jdbc, authorization, audit, clock);
    }

    @Bean
    @ConditionalOnProperty(prefix = "minduel.admin", name = "local-provider-enabled", havingValue = "true")
    AdminIdentityAssertionVerifier localAdminAssertionVerifier(RuntimeProperties.Admin admin) {
        return new LocalAdminAssertionVerifier(
                IdentityRuntimeConfig.decodeKey(admin.localProviderKey(), "admin-local-provider-key"),
                admin.localIssuer().toString());
    }

    @Bean
    AdminSessionService adminSessionService(
            SpringDataAdminIdentityRepository identities,
            SpringDataAdminSessionRepository sessions,
            AdminIdentityAssertionVerifier assertions,
            RuntimeProperties.Admin admin,
            Clock clock) {
        return new AdminSessionService(
                identities,
                sessions,
                assertions,
                clock,
                admin.inactivityTimeout(),
                admin.absoluteTimeout(),
                admin.stepUpTtl(),
                new SecureRandom());
    }
}
