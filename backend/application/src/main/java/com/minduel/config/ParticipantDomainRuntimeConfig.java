package com.minduel.config;

import com.minduel.assessment.application.AffinitySummaryService;
import com.minduel.assessment.application.AssessmentRetakePolicy;
import com.minduel.assessment.application.AssessmentRetentionService;
import com.minduel.assessment.application.GetAffinitySummaryUseCase;
import com.minduel.assessment.application.ObjectForbiddenException;
import com.minduel.assessment.application.port.RawResponseRetentionPort;
import com.minduel.assessment.application.port.ResearchRetentionConsentPort;
import com.minduel.assessment.domain.AffinityConfidence32;
import com.minduel.assessment.domain.AffinityVector32;
import com.minduel.assessment.domain.AffinityVectorRepository;
import com.minduel.audit.domain.AuditEvent;
import com.minduel.audit.domain.AuditEventRepository;
import com.minduel.battle.application.media.MediaAccountEligibilityPort;
import com.minduel.catalogue.application.port.CatalogueCacheInvalidationPort;
import com.minduel.catalogue.application.port.RoundExistencePort;
import com.minduel.consent.application.LiveEligibilityPolicy;
import com.minduel.consent.domain.ConsentDecision;
import com.minduel.consent.domain.ConsentRecordRepository;
import com.minduel.consent.domain.PolicyType;
import com.minduel.identity.infrastructure.crypto.AesGcmIdentityCrypto;
import com.minduel.matchmaking.application.port.AccountEligibilityPort;
import com.minduel.matchmaking.application.port.AdultPolicyEligibilityPort;
import com.minduel.matchmaking.application.port.MatchingConsentPort;
import com.minduel.profile.application.port.AliasCryptoPort;
import com.minduel.profile.application.port.BlockContextAuthorisationPort;
import com.minduel.profile.application.port.PairReservationInvalidationPort;
import com.minduel.profile.application.port.ProfileAuditPort;
import com.minduel.profile.application.port.SeverePairExclusionPort;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;

/** Real cross-module adapters for participant profile, assessment, catalogue and live eligibility. */
@Configuration(proxyBeanMethods = false)
class ParticipantDomainRuntimeConfig {
    @Bean
    AliasCryptoPort aliasCryptoPort(RuntimeProperties.Authentication authentication) {
        var crypto = new AesGcmIdentityCrypto(
                IdentityRuntimeConfig.decodeKey(authentication.identityHmacKey(), "identity-hmac-key"),
                IdentityRuntimeConfig.decodeKey(authentication.identityEncryptionKey(), "identity-encryption-key"));
        return new AliasCryptoPort() {
            @Override
            public byte[] encryptAlias(String displayAlias) {
                return crypto.encryptEmail("alias\0" + displayAlias);
            }

            @Override
            public byte[] lookupHash(String canonicalAlias) {
                return crypto.emailLookupHash("alias\0" + canonicalAlias);
            }
        };
    }

    @Bean
    ProfileAuditPort profileAuditPort(JdbcTemplate jdbc) {
        return (correlationId, actorAccountId, action, resourceType, resourceId, attributes) -> {
            if (!"participant_profile".equals(resourceType)) throw new IllegalArgumentException("Invalid profile audit resource");
            Long version = attributes.containsKey("version") ? Long.valueOf(attributes.get("version")) : 0L;
            jdbc.queryForObject("SELECT minduel.append_profile_audit_event(?,?,?,?,?)", Boolean.class,
                    correlationId, actorAccountId, action, parseUuid(resourceId), version);
        };
    }

    @Bean
    BlockContextAuthorisationPort blockContextAuthorisationPort(JdbcTemplate jdbc) {
        return (actor, type, contextId) -> switch (type) {
            case BATTLE, HISTORY ->
                Boolean.TRUE.equals(jdbc.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM minduel.battle_participant WHERE battle_id=? AND account_id=?)",
                        Boolean.class,
                        contextId,
                        actor));
            case REPORT ->
                Boolean.TRUE.equals(jdbc.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM minduel.report WHERE id=? AND reporter_account_id=?)",
                        Boolean.class,
                        contextId,
                        actor));
        };
    }

    @Bean
    PairReservationInvalidationPort pairReservationInvalidationPort(JdbcTemplate jdbc) {
        return (accountA, accountB) -> jdbc.update(
                "UPDATE minduel.match_reservation SET state='RELEASED', lease_version=lease_version+1 "
                        + "WHERE state IN ('RESERVED','ACCEPTED') "
                        + "AND ((account_a_id=? AND account_b_id=?) OR (account_a_id=? AND account_b_id=?))",
                accountA,
                accountB,
                accountB,
                accountA);
    }

    @Bean
    SeverePairExclusionPort severePairExclusionPort(JdbcTemplate jdbc) {
        return (accountA, accountB, at) -> Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM minduel.pair_exclusion "
                        + "WHERE active AND account_low=LEAST(?::uuid,?::uuid) "
                        + "AND account_high=GREATEST(?::uuid,?::uuid) AND (expires_at IS NULL OR expires_at>?))",
                Boolean.class,
                accountA,
                accountB,
                accountA,
                accountB,
                at));
    }

    @Bean
    AccountEligibilityPort accountEligibilityPort(JdbcTemplate jdbc) {
        return accountId -> Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM minduel.account WHERE id=? AND status='ACTIVE')",
                Boolean.class,
                accountId));
    }

    @Bean
    AdultPolicyEligibilityPort adultPolicyEligibilityPort(LiveEligibilityPolicy eligibility) {
        return accountId -> eligibility.evaluate(accountId).eligible();
    }

    @Bean
    MediaAccountEligibilityPort mediaAccountEligibilityPort(LiveEligibilityPolicy eligibility) {
        return accountId -> eligibility.evaluate(accountId).eligible();
    }

    @Bean
    MatchingConsentPort matchingConsentPort(ConsentRecordRepository consents) {
        return accountId -> consents.findLatest(accountId, PolicyType.MATCHING_USE.name())
                .map(record -> record.consentDecision() == ConsentDecision.ACCEPT)
                .orElse(false);
    }

    @Bean
    GetAffinitySummaryUseCase getAffinitySummaryUseCase(
            AffinityVectorRepository vectors, AffinitySummaryService summaries, AssessmentRetakePolicy retakes) {
        return (query, actor) -> {
            UUID accountId = actor.accountId().orElseThrow(ObjectForbiddenException::new);
            var vector = vectors.findCurrentByAccount(accountId).orElseThrow(ObjectForbiddenException::new);
            var view = summaries.summarize(
                    vector.id(),
                    AffinityVector32.of(toDecimals(vector.values())),
                    AffinityConfidence32.of(vector.confidenceValues()),
                    query.language(),
                    vector.matchingEnabled());
            var retake = retakes.evaluate(accountId, vector.assessmentVersionId());
            OffsetDateTime allowedAt = retake.cooldownEndsAt()
                    .map(value -> OffsetDateTime.ofInstant(value, ZoneOffset.UTC))
                    .orElse(null);
            return summaries.toResult(view, allowedAt);
        };
    }

    @Bean
    RawResponseRetentionPort rawResponseRetentionPort(JdbcTemplate jdbc) {
        return new JdbcRawResponseRetentionPort(jdbc);
    }

    @Bean
    ResearchRetentionConsentPort researchRetentionConsentPort(ConsentRecordRepository consents) {
        return accountId -> consents.findLatest(accountId, "RESEARCH_RETENTION")
                .map(record -> record.consentDecision() == ConsentDecision.ACCEPT)
                .orElse(false);
    }

    @Bean
    AssessmentRetentionScheduler assessmentRetentionScheduler(
            AssessmentRetentionService retention, DistributedJobLease leases) {
        return new AssessmentRetentionScheduler(retention, leases);
    }

    @Bean
    CatalogueCacheInvalidationPort catalogueCacheInvalidationPort(
            org.springframework.data.redis.core.StringRedisTemplate redis) {
        return new CatalogueCacheInvalidationPort() {
            @Override
            public void invalidateAndroidCatalogueCaches(String catalogueVersion, String contentHash) {
                publish("android", catalogueVersion, contentHash);
            }

            @Override
            public void invalidateAdminCatalogueCaches(String catalogueVersion, String contentHash) {
                publish("admin", catalogueVersion, contentHash);
            }

            private void publish(String audience, String version, String hash) {
                redis.convertAndSend("minduel:catalogue:invalidate", audience + ':' + version + ':' + hash);
            }
        };
    }

    @Bean
    RoundExistencePort roundExistencePort(JdbcTemplate jdbc) {
        return (battleId, questionVersionId) -> Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM minduel.battle_round WHERE battle_id=? AND question_version_id=?)",
                Boolean.class,
                battleId,
                questionVersionId));
    }

    private static UUID parseUuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static java.math.BigDecimal[] toDecimals(float[] values) {
        java.math.BigDecimal[] result = new java.math.BigDecimal[values.length];
        for (int i = 0; i < values.length; i++) {
            result[i] = java.math.BigDecimal.valueOf(values[i]);
        }
        return result;
    }

    static final class AssessmentRetentionScheduler {
        private final AssessmentRetentionService retention;
        private final DistributedJobLease leases;

        AssessmentRetentionScheduler(AssessmentRetentionService retention, DistributedJobLease leases) {
            this.retention = retention;
            this.leases = leases;
        }

        @Scheduled(fixedDelayString = "${minduel.assessment.retention-scan-delay:PT1H}")
        void purgeDueResponses() {
            leases.run("assessment-retention", retention::processDuePurges);
        }
    }

    static final class JdbcRawResponseRetentionPort implements RawResponseRetentionPort {
        private final JdbcTemplate jdbc;

        JdbcRawResponseRetentionPort(JdbcTemplate jdbc) {
            this.jdbc = jdbc;
        }

        @Override
        public void schedulePurge(RawResponsePurgeJob job) {
            jdbc.update(
                    "INSERT INTO minduel.assessment_response_purge_job "
                            + "(vector_id,account_id,assessment_version_id,vector_created_at,purge_at,completed_at) "
                            + "VALUES (?,?,?,?,?,?) ON CONFLICT (vector_id) DO UPDATE SET purge_at=EXCLUDED.purge_at",
                    job.vectorId(),
                    job.accountId(),
                    job.assessmentVersionId(),
                    java.sql.Timestamp.from(job.vectorCreatedAt()),
                    java.sql.Timestamp.from(job.purgeAt()),
                    job.completedAt() == null ? null : java.sql.Timestamp.from(job.completedAt()));
        }

        @Override
        public List<RawResponsePurgeJob> findDue(Instant now) {
            return jdbc.query(
                    "SELECT vector_id,account_id,assessment_version_id,vector_created_at,purge_at,completed_at "
                            + "FROM minduel.assessment_response_purge_job "
                            + "WHERE completed_at IS NULL AND purge_at<=? ORDER BY purge_at FOR UPDATE SKIP LOCKED",
                    (rs, row) -> new RawResponsePurgeJob(
                            rs.getObject(1, UUID.class),
                            rs.getObject(2, UUID.class),
                            rs.getObject(3, UUID.class),
                            rs.getTimestamp(4).toInstant(),
                            rs.getTimestamp(5).toInstant(),
                            rs.getTimestamp(6) == null
                                    ? null
                                    : rs.getTimestamp(6).toInstant()),
                    java.sql.Timestamp.from(now));
        }

        @Override
        public int deleteRawResponses(UUID accountId, UUID assessmentVersionId) {
            return jdbc.update(
                    "DELETE FROM minduel.assessment_response r USING minduel.assessment_progress p "
                            + "WHERE r.progress_id=p.id AND p.account_id=? AND p.assessment_version_id=?",
                    accountId,
                    assessmentVersionId);
        }

        @Override
        public void markCompleted(UUID vectorId, Instant completedAt) {
            jdbc.update(
                    "UPDATE minduel.assessment_response_purge_job SET completed_at=? "
                            + "WHERE vector_id=? AND completed_at IS NULL",
                    java.sql.Timestamp.from(completedAt),
                    vectorId);
        }
    }
}
