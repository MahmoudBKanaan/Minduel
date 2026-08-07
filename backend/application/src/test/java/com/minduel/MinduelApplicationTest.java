package com.minduel;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.Socket;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** Complete dependency-backed application context acceptance, not an annotation inspection. */
@Tag("database-integration")
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@org.springframework.test.context.bean.override.mockito.MockitoBean(
        types = {
            com.minduel.battle.application.GetBattleSnapshotUseCase.class,
            com.minduel.battle.application.GetHistoryUseCase.class,
            com.minduel.battle.application.port.CompetitionOptionsPort.class,
            com.minduel.battle.application.port.ProgressionAwardPort.class,
            com.minduel.progression.application.ExperienceUpdatedPublisher.class,
            com.minduel.progression.application.ProgressionTotalAdjustmentPort.class,
            com.minduel.safety.application.ModeratorAuthorityPort.class,
            com.minduel.safety.application.ReportContextPort.class,
            com.minduel.safety.application.SafetyOperationalAlertPort.class,
            com.minduel.safety.application.SensitiveNoteCipher.class,
            com.minduel.privacy.application.GetDeletionStatusUseCase.class,
            com.minduel.privacy.application.GetExportStatusUseCase.class,
            com.minduel.privacy.application.RequestDeletionUseCase.class,
            com.minduel.privacy.application.RequestExportUseCase.class,
            com.minduel.notification.application.DeletePushTokenUseCase.class,
            com.minduel.notification.application.GetNotificationPreferencesUseCase.class,
            com.minduel.notification.application.RegisterPushTokenUseCase.class,
            com.minduel.notification.application.UpdateNotificationPreferencesUseCase.class
        })
final class MinduelApplicationTest {
    private static final String LOCAL_SECRET = "synthetic-local-application-secret-0123456789";
    private static final DockerImageName POSTGRES = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES)
            .withDatabaseName("minduel_context")
            .withUsername("postgres")
            .withPassword(LOCAL_SECRET);

    @Container
    private static final GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse(
                    "redis:8.8@sha256:234c902a2db49461a129e2d4aeff85b28cf20187ed274a67f6e50995fa713c7b"))
            .withCommand("redis-server", "--requirepass", LOCAL_SECRET)
            .withExposedPorts(6379)
            .waitingFor(Wait.forListeningPort());

    @Container
    private static final GenericContainer<?> mail = new GenericContainer<>("axllent/mailpit:v1.27.11")
            .withExposedPorts(1025, 8025)
            .waitingFor(Wait.forListeningPort());

    @Container
    private static final GenericContainer<?> liveKit = new GenericContainer<>(
                    DockerImageName.parse(
                            "livekit/livekit-server:v1.13.5@sha256:3497163e15c48fef6e7830c78716f9e9d5edc28abf7aa90b61c86e93bbc306b1"))
            .withCommand("--dev", "--bind", "0.0.0.0")
            .withExposedPorts(7880)
            .waitingFor(Wait.forListeningPort());

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws Exception {
        try (var connection = DriverManager.getConnection(
                        postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                var statement = connection.createStatement()) {
            Path repository = repositoryRoot();
            statement.execute(Files.readString(repository.resolve("infrastructure/postgres/init/002_roles.sql")));
        }
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.flyway.user", postgres::getUsername);
        registry.add("spring.flyway.password", postgres::getPassword);
        registry.add("spring.flyway.locations", () -> "classpath:db/migration");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
        registry.add("spring.data.redis.password", () -> LOCAL_SECRET);
        registry.add("spring.mail.host", mail::getHost);
        registry.add("spring.mail.port", () -> mail.getMappedPort(1025));

        registry.add("minduel.server.host", () -> "127.0.0.1");
        registry.add("minduel.server.port", () -> "8080");
        registry.add("minduel.server.tls", () -> "false");
        registry.add("minduel.database.host", postgres::getHost);
        registry.add("minduel.database.port", postgres::getFirstMappedPort);
        registry.add("minduel.database.name", postgres::getDatabaseName);
        registry.add("minduel.database.jdbc-url", postgres::getJdbcUrl);
        registry.add("minduel.database.username", postgres::getUsername);
        registry.add("minduel.database.password", postgres::getPassword);
        registry.add("minduel.database.tls", () -> "false");
        registry.add("minduel.database.tls-required", () -> "false");
        registry.add("minduel.database.maximum-pool-size", () -> "10");
        registry.add("minduel.redis.host", redis::getHost);
        registry.add("minduel.redis.port", () -> redis.getMappedPort(6379));
        registry.add("minduel.redis.password", () -> LOCAL_SECRET);
        registry.add("minduel.redis.tls", () -> "false");
        registry.add("minduel.redis.database", () -> "0");
        registry.add("minduel.auth.signing-key", () -> LOCAL_SECRET);
        registry.add("minduel.auth.algorithm-version", () -> "v1");
        registry.add("minduel.auth.access-token-ttl", () -> "PT5M");
        registry.add("minduel.auth.refresh-session-ttl", () -> "P30D");
        registry.add("minduel.auth.rotate-refresh-on-every-refresh", () -> "true");
        registry.add("minduel.authentication.signing-key", () -> LOCAL_SECRET);
        registry.add("minduel.authentication.refresh-hmac-key", () -> "cmVmcmVzaC1rZXktbG9jYWwtMzItYnl0ZXMtMDAwMDAw");
        registry.add("minduel.authentication.identity-hmac-key", () -> "aWRlbnRpdHktaG1hYy1sb2NhbC0zMmJ5dGVzLTAwMDA=");
        registry.add(
                "minduel.authentication.identity-encryption-key", () -> "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=");
        registry.add("minduel.authentication.local-provider-key", () -> "cHJvdmlkZXIta2V5LWxvY2FsLTMyLWJ5dGVzLTAwMDAw");
        registry.add("minduel.authentication.local-provider-enabled", () -> "true");
        registry.add("minduel.authentication.issuer", () -> "minduel-local");
        registry.add("minduel.authentication.audience", () -> "minduel-android");
        registry.add("minduel.authentication.access-token-ttl", () -> "PT5M");
        registry.add("minduel.authentication.refresh-token-ttl", () -> "P30D");
        registry.add("minduel.authentication.magic-link-ttl", () -> "PT15M");
        registry.add(
                "minduel.authentication.magic-link-base-url",
                () -> "https://api.minduel.local/v1/auth/magic-link/redeem");
        registry.add("minduel.queue.algorithm-version", () -> "v1");
        registry.add("minduel.queue.maximum-wait", () -> "PT2M");
        registry.add("minduel.battle.algorithm-version", () -> "v1");
        registry.add("minduel.media.host", liveKit::getHost);
        registry.add("minduel.media.tls", () -> "false");
        registry.add("minduel.media.recording-enabled", () -> "false");
        registry.add("minduel.media.live-kit-secret", () -> LOCAL_SECRET);
        registry.add("minduel.security.tls-required", () -> "false");
        registry.add("minduel.security.kms-key-id", () -> "synthetic-local-kms");
        registry.add("minduel.retention.session-data", () -> "P1D");
        registry.add("minduel.retention.audit-data", () -> "P365D");
        registry.add("minduel.notification.enabled", () -> "false");
        registry.add("minduel.notification.provider", () -> "disabled");
        registry.add("minduel.notification.credentials", () -> "");
        registry.add("minduel.feature.controls.random-matching", () -> "true");
        registry.add("minduel.websocket.endpoint", () -> "/ws/battles");
        registry.add("minduel.websocket.heartbeat-interval", () -> "PT15S");
        registry.add("minduel.websocket.maximum-message-bytes", () -> "65536");
        registry.add(
                "minduel.livekit.control-url", () -> "http://" + liveKit.getHost() + ':' + liveKit.getMappedPort(7880));
        registry.add(
                "minduel.livekit.signaling-url", () -> "ws://" + liveKit.getHost() + ':' + liveKit.getMappedPort(7880));
        registry.add("minduel.livekit.api-key", () -> "devkey01");
        registry.add("minduel.livekit.api-secret", () -> LOCAL_SECRET);
        registry.add("minduel.turn.urls[0]", () -> "turn://127.0.0.1:3478");
        registry.add("minduel.turn.username", () -> "synthetic-local-turn");
        registry.add("minduel.turn.password", () -> LOCAL_SECRET);
        registry.add("minduel.mail.host", mail::getHost);
        registry.add("minduel.mail.port", () -> mail.getMappedPort(1025));
        registry.add("minduel.mail.from", () -> "no-reply@minduel.local");
        registry.add("minduel.mail.start-tls", () -> "false");
        registry.add("minduel.mail.connection-timeout", () -> "PT5S");
        registry.add("minduel.features.public-registration-enabled", () -> "true");
        registry.add("minduel.features.random-matching-enabled", () -> "true");
        registry.add("minduel.features.competition-queue-enabled", () -> "true");
        registry.add("minduel.features.live-audio-enabled", () -> "true");
        registry.add("minduel.features.progression-enabled", () -> "true");
        registry.add("minduel.features.assessment-enabled", () -> "true");
        registry.add("minduel.features.notification-delivery-enabled", () -> "true");
        registry.add("minduel.features.admin-mutations-enabled", () -> "true");
        registry.add("minduel.features.outbox-dispatch-enabled", () -> "true");
        registry.add("minduel.origins.allowed[0]", () -> "https://admin.minduel.local");
        registry.add("minduel.limits.request-body-bytes", () -> "65536");
        registry.add("minduel.limits.requests-per-minute", () -> "120");
        registry.add("minduel.limits.maximum-queue-depth", () -> "1000");
        registry.add("minduel.limits.maximum-active-rooms", () -> "100");
        registry.add("minduel.limits.shutdown-timeout", () -> "PT30S");
    }

    private static Path repositoryRoot() {
        Path candidate = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        while (candidate != null) {
            if (Files.isDirectory(candidate.resolve("infrastructure"))
                    && Files.isDirectory(candidate.resolve("backend"))) {
                return candidate;
            }
            candidate = candidate.getParent();
        }
        throw new IllegalStateException("Unable to locate the Minduel repository root");
    }

    @Autowired
    private DataSource dataSource;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private JavaMailSender mailSender;

    @Autowired
    private Clock clock;

    @Autowired
    private Environment environment;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    @Autowired
    private com.minduel.common.idempotency.IdempotencyService idempotencyService;

    @Autowired
    private com.minduel.common.outbox.OutboxRepository outboxRepository;

    @LocalServerPort
    private int serverPort;

    @Test
    void bootsCompleteContextAndTalksToEveryRequiredDependency() throws Exception {
        assertRealParticipantDomainAdapters();
        assertThat(new JdbcTemplate(dataSource).queryForObject("SELECT 1", Integer.class))
                .isEqualTo(1);
        assertThat(redisTemplate.getConnectionFactory().getConnection().ping()).isEqualTo("PONG");
        assertAtomicQueueLifecycle();
        assertPersistedMatchmakingQueries();
        assertDurableMatchToBattleRuntime();
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom("no-reply@minduel.local");
        message.setTo("participant@example.invalid");
        message.setSubject("Minduel local context test");
        message.setText("Synthetic local mail only.");
        mailSender.send(message);
        try (Socket ignored = new Socket(liveKit.getHost(), liveKit.getMappedPort(7880))) {
            assertThat(ignored.isConnected()).isTrue();
        }
        assertThat(serverPort).isPositive();
        assertThat(clock.getZone()).isEqualTo(ZoneOffset.UTC);
        assertThat(environment.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");

        HttpClient client = HttpClient.newHttpClient();
        var readiness = client.send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + serverPort + "/actuator/health/readiness"))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(readiness.statusCode()).isEqualTo(200);
        assertThat(readiness.body()).contains("\"status\":\"UP\"").doesNotContain("postgres", "redis", "exception");

        java.util.concurrent.atomic.AtomicInteger executions = new java.util.concurrent.atomic.AtomicInteger();
        UUID idempotencyAccount = UUID.randomUUID();
        var first = idempotencyService.execute(
                idempotencyAccount,
                "context-acceptance",
                "context-idempotency-key-0001",
                "{\"value\":1}".getBytes(StandardCharsets.UTF_8),
                () -> {
                    executions.incrementAndGet();
                    return new com.minduel.common.idempotency.IdempotencyService.SafeResponse(
                            200, "result:context-acceptance");
                });
        var replay = idempotencyService.execute(
                idempotencyAccount,
                "context-acceptance",
                "context-idempotency-key-0001",
                "{\"value\":1}".getBytes(StandardCharsets.UTF_8),
                () -> new com.minduel.common.idempotency.IdempotencyService.SafeResponse(200, "result:unexpected"));
        assertThat(replay).isEqualTo(first);
        assertThat(executions).hasValue(1);

        UUID outboxId = UUID.randomUUID();
        java.time.Instant outboxNow = clock.instant();
        outboxRepository.insert(new com.minduel.common.outbox.OutboxEvent(
                outboxId,
                "context-acceptance",
                UUID.randomUUID(),
                "context.accepted",
                1,
                Map.of("state", "synthetic"),
                outboxNow,
                outboxNow));
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        for (int attempt = 0;
                attempt < 50
                        && jdbc.queryForObject(
                                        "SELECT published_at IS NOT NULL FROM minduel.outbox_event WHERE id=?",
                                        Boolean.class,
                                        outboxId)
                                .equals(Boolean.FALSE);
                attempt++) {
            Thread.sleep(100);
        }
        assertThat(jdbc.queryForObject(
                        "SELECT published_at IS NOT NULL FROM minduel.outbox_event WHERE id=?",
                        Boolean.class,
                        outboxId))
                .isTrue();

        var prometheus = client.send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + serverPort + "/actuator/prometheus"))
                        .header("Accept", "*/*")
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(prometheus.statusCode()).as(prometheus.body()).isEqualTo(200);
        assertThat(prometheus.body()).contains("minduel_outbox_published_total");
        String accessToken = authenticateThroughLocalMagicLink(client);
        var authenticatedResponse = client.send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + serverPort + "/v1/sessions"))
                        .header("Authorization", "Bearer " + accessToken)
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(authenticatedResponse.statusCode()).isEqualTo(200);
        assertThat(objectMapper
                        .readTree(authenticatedResponse.body())
                        .path("sessions")
                        .isArray())
                .isTrue();

        var protectedResponse = client.send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + serverPort + "/v1/private-probe"))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(protectedResponse.statusCode()).isEqualTo(401);
        String responseCorrelation =
                protectedResponse.headers().firstValue("X-Correlation-Id").orElseThrow();
        assertThat(protectedResponse.body()).contains("\"correlationId\":\"" + responseCorrelation + "\"");

        var adminResponse = client.send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + serverPort + "/admin/private-probe"))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(adminResponse.statusCode()).isEqualTo(401);
    }

    private void assertRealParticipantDomainAdapters() {
        for (Class<?> adapterType : java.util.List.of(
                com.minduel.identity.application.port.ProviderAssertionPort.class,
                com.minduel.identity.application.port.SessionCredentialIssuer.class,
                com.minduel.identity.application.port.IdentityCryptoPort.class,
                com.minduel.identity.application.port.IdentityRateLimitPort.class,
                com.minduel.identity.application.port.MagicLinkNotificationPort.class,
                com.minduel.identity.application.ListSessionsUseCase.CurrentSessionResolver.class,
                com.minduel.identity.application.port.PresenceInvalidationPort.class,
                com.minduel.identity.application.port.LiveEligibilityRevocationPort.class,
                com.minduel.profile.application.port.AliasCryptoPort.class,
                com.minduel.profile.application.port.BlockContextAuthorisationPort.class,
                com.minduel.profile.application.port.PairReservationInvalidationPort.class,
                com.minduel.profile.application.port.ProfileAuditPort.class,
                com.minduel.profile.application.port.SeverePairExclusionPort.class,
                com.minduel.assessment.application.GetAffinitySummaryUseCase.class,
                com.minduel.assessment.application.port.RawResponseRetentionPort.class,
                com.minduel.assessment.application.port.ResearchRetentionConsentPort.class,
                com.minduel.catalogue.application.port.CatalogueCacheInvalidationPort.class,
                com.minduel.catalogue.application.port.RoundExistencePort.class,
                com.minduel.matchmaking.application.port.AccountEligibilityPort.class,
                com.minduel.matchmaking.application.port.AdultPolicyEligibilityPort.class,
                com.minduel.matchmaking.application.port.MatchingConsentPort.class,
                com.minduel.matchmaking.application.port.ApproximateVectorCandidatePort.class,
                com.minduel.matchmaking.application.port.AssessmentVectorPort.class,
                com.minduel.matchmaking.application.port.AtomicMatchReservationPort.class,
                com.minduel.matchmaking.application.port.BattleCreationPort.class,
                com.minduel.matchmaking.application.port.BattleQuestionSetPort.class,
                com.minduel.matchmaking.application.port.ChurnCooldownPort.class,
                com.minduel.matchmaking.application.port.CompetitionJoinabilityPort.class,
                com.minduel.matchmaking.application.port.CompetitionRecommendationPort.class,
                com.minduel.matchmaking.application.port.ContentBoundaryPort.class,
                com.minduel.matchmaking.application.port.ExactPartitionCandidatePort.class,
                com.minduel.matchmaking.application.port.JoinRateLimitPort.class,
                com.minduel.matchmaking.application.port.LiveContextPort.class,
                com.minduel.matchmaking.application.port.MatchEventPublisher.class,
                com.minduel.matchmaking.application.port.MatchReservationStore.class,
                com.minduel.matchmaking.application.port.PairExclusionPort.class,
                com.minduel.matchmaking.application.port.PresencePort.class,
                com.minduel.matchmaking.application.port.ProtocolCompatibilityPort.class,
                com.minduel.matchmaking.application.port.QuestionCandidatePort.class,
                com.minduel.matchmaking.application.port.QueueCleanupPort.class,
                com.minduel.matchmaking.application.port.QueueDepthPort.class,
                com.minduel.matchmaking.application.port.QueueMembershipPort.class,
                com.minduel.matchmaking.application.port.QueueRestorePort.class,
                com.minduel.matchmaking.application.port.RegionGroupPort.class,
                com.minduel.matchmaking.application.port.SessionValidationPort.class,
                com.minduel.matchmaking.infrastructure.redis.RedisQueueCommands.class,
                com.minduel.matchmaking.infrastructure.redis.RedisScriptExecutor.class,
                com.minduel.battle.application.port.BattleAggregatePort.class,
                com.minduel.battle.application.port.BattleQuestionPreparationPort.class,
                com.minduel.battle.application.port.BattleCommandIdempotencyPort.class,
                com.minduel.battle.application.port.BattleCommandPersistencePort.class,
                com.minduel.battle.application.port.BattleDeadlineStore.class,
                com.minduel.battle.application.port.TimeoutCommandQueue.class,
                com.minduel.battle.application.media.MediaAccountEligibilityPort.class)) {
            Object adapter = applicationContext.getBean(adapterType);
            assertThat(org.mockito.Mockito.mockingDetails(adapter).isMock())
                    .as(adapterType.getName())
                    .isFalse();
        }
    }

    private void assertAtomicQueueLifecycle() {
        var memberships =
                applicationContext.getBean(com.minduel.matchmaking.application.port.QueueMembershipPort.class);
        UUID accountId = UUID.randomUUID();
        UUID membershipId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        var partition = com.minduel.matchmaking.domain.QueuePartition.random("en", "v1", "local");
        var joinedAt = java.time.Instant.now(clock);

        memberships.enqueue(membershipId, accountId, partition, joinedAt, "context-test-idempotency-key", sessionId);
        assertThat(memberships.findByAccount(accountId)).isPresent();
        assertThat(redisTemplate.opsForValue().get("account-live-context:" + accountId))
                .isEqualTo("QUEUE:" + membershipId);
        assertThat(memberships.refreshTtl(accountId, membershipId, joinedAt.plusSeconds(1)))
                .isTrue();
        assertThat(memberships.removeByAccount(accountId)).isPresent();
        assertThat(memberships.findByAccount(accountId)).isEmpty();
        assertThat(redisTemplate.opsForValue().get("account-live-context:" + accountId))
                .isNull();
    }

    private void assertPersistedMatchmakingQueries() {
        UUID accountA = UUID.randomUUID();
        UUID accountB = UUID.randomUUID();
        UUID competition = UUID.randomUUID();
        var boundaries = applicationContext.getBean(com.minduel.matchmaking.application.port.ContentBoundaryPort.class);
        var pairExclusions =
                applicationContext.getBean(com.minduel.matchmaking.application.port.PairExclusionPort.class);
        var assessment =
                applicationContext.getBean(com.minduel.matchmaking.application.port.AssessmentVectorPort.class);
        var joinability =
                applicationContext.getBean(com.minduel.matchmaking.application.port.CompetitionJoinabilityPort.class);
        var recommendations = applicationContext.getBean(
                com.minduel.matchmaking.application.port.CompetitionRecommendationPort.class);
        var questions =
                applicationContext.getBean(com.minduel.matchmaking.application.port.QuestionCandidatePort.class);

        assertThat(boundaries.acceptsBoundaries(accountA, java.util.List.of("violence")))
                .isTrue();
        assertThat(pairExclusions.isBlocked(accountA, accountB)).isFalse();
        assertThat(pairExclusions.isSeverePairExcluded(accountA, accountB)).isFalse();
        assertThat(assessment.hasCompleteEligibleVector(accountA)).isFalse();
        assertThat(joinability.evaluate(competition, "en"))
                .isEqualTo(com.minduel.matchmaking.application.port.CompetitionJoinabilityPort.Outcome.NOT_JOINABLE);
        assertThat(recommendations.listRecommendable("en", accountA, accountB)).isNotNull();
        assertThat(recommendations.approvedNeutralFallback("en")).isNotNull();
        assertThat(questions.listForBattle(competition, "en", accountA, accountB))
                .isEmpty();
    }

    private void assertDurableMatchToBattleRuntime() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID avatarId = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO minduel.avatar(id,version,asset_key,alt_en,alt_ar,lifecycle,licence_ref,content_hash) "
                        + "VALUES (?,1,?,?,?,'ACTIVE','synthetic-local-test',?)",
                avatarId,
                "context/" + avatarId,
                "Synthetic avatar",
                "صورة اختبارية",
                "0".repeat(64));
        UUID rawA = UUID.randomUUID();
        UUID rawB = UUID.randomUUID();
        var pair = com.minduel.matchmaking.application.ReserveMatchUseCase.order(rawA, rawB);
        for (UUID accountId : java.util.List.of(pair.a(), pair.b())) {
            jdbc.update("INSERT INTO minduel.account(id,status) VALUES (?,'ACTIVE')", accountId);
            jdbc.update(
                    "INSERT INTO minduel.participant_profile(account_id,alias,alias_canonical,avatar_id,language) "
                            + "VALUES (?,?,?,?, 'en')",
                    accountId,
                    "Local-" + accountId.toString().substring(0, 8),
                    "local-" + accountId,
                    avatarId);
        }

        java.time.Instant reservedAt = java.time.Instant.now(clock);
        UUID matchId = UUID.randomUUID();
        var reservation = new com.minduel.matchmaking.domain.MatchReservation(
                matchId,
                pair.a(),
                pair.b(),
                "RANDOM",
                "en",
                null,
                "context-v1",
                Map.of("partitionKey", "queue:random:en:v1:local"),
                0,
                reservedAt,
                reservedAt.plusSeconds(20),
                "RESERVED",
                null,
                null);
        var reservations =
                applicationContext.getBean(com.minduel.matchmaking.application.port.MatchReservationStore.class);
        assertThat(reservations.save(reservation).expiresAt()).isEqualTo(reservedAt.plusSeconds(20));

        var creation = applicationContext.getBean(com.minduel.matchmaking.application.port.BattleCreationPort.class);
        UUID firstBattle = creation.createBattleFromAcceptedMatch(reservation);
        UUID replayedBattle = creation.createBattleFromAcceptedMatch(reservation);
        reservations.markAccepted(matchId, reservedAt.plusSeconds(1));
        assertThat(replayedBattle).isEqualTo(firstBattle);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM minduel.battle WHERE match_reservation_id=?", Integer.class, matchId))
                .isEqualTo(1);

        var aggregates = applicationContext.getBean(com.minduel.battle.application.port.BattleAggregatePort.class);
        assertThat(aggregates.findById(firstBattle)).isPresent();
        var commandIds =
                applicationContext.getBean(com.minduel.battle.application.port.BattleCommandIdempotencyPort.class);
        UUID commandId = UUID.randomUUID();
        commandIds.putResult(pair.a(), commandId, "1:1:1");
        assertThat(commandIds.findResult(pair.a(), commandId)).contains("1:1:1");

        var deadlines = applicationContext.getBean(com.minduel.battle.application.port.BattleDeadlineStore.class);
        for (var kind : com.minduel.battle.application.BattleTimeoutKind.values()) {
            String key = "context:" + firstBattle + ':' + kind;
            deadlines.upsert(new com.minduel.battle.application.port.BattleDeadlineStore.DeadlineRecord(
                    UUID.randomUUID(), firstBattle, kind, 0, reservedAt.plusSeconds(86_400), key, false, reservedAt));
            assertThat(deadlines.findByIdempotencyKey(key)).isPresent();
        }
    }

    private String authenticateThroughLocalMagicLink(HttpClient client) throws Exception {
        String requestJson = objectMapper.writeValueAsString(Map.of(
                "email", "local-participant@example.invalid",
                "language", "en",
                "redirectNonce", "local-redirect-nonce-123"));
        var requested = client.send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + serverPort + "/v1/auth/magic-link"))
                        .header("Content-Type", "application/json")
                        .header("Idempotency-Key", "magic-request-key-0001")
                        .POST(HttpRequest.BodyPublishers.ofString(requestJson))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(requested.statusCode()).isEqualTo(202);

        URI messagesUri = URI.create("http://" + mail.getHost() + ':' + mail.getMappedPort(8025) + "/api/v1/messages");
        var messages =
                client.send(HttpRequest.newBuilder(messagesUri).GET().build(), HttpResponse.BodyHandlers.ofString());
        var summaries = objectMapper.readTree(messages.body()).path("messages");
        assertThat(summaries.isArray()).isTrue();
        String messageId = summaries.get(0).path("ID").asText();
        var message = client.send(
                HttpRequest.newBuilder(URI.create("http://" + mail.getHost() + ':' + mail.getMappedPort(8025)
                                + "/api/v1/message/" + messageId))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        String text = objectMapper.readTree(message.body()).path("Text").asText();
        java.util.regex.Matcher tokenMatch =
                java.util.regex.Pattern.compile("token=([^&\\s]+)").matcher(text);
        assertThat(tokenMatch.find()).isTrue();
        String token = URLDecoder.decode(tokenMatch.group(1), StandardCharsets.UTF_8);

        String redeemJson = objectMapper.writeValueAsString(
                Map.of("token", token, "deviceId", UUID.randomUUID(), "deviceName", "Local Context Device"));
        var redeemed = client.send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + serverPort + "/v1/auth/magic-link/redeem"))
                        .header("Content-Type", "application/json")
                        .header("Idempotency-Key", "magic-redeem-key-0001")
                        .POST(HttpRequest.BodyPublishers.ofString(redeemJson))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(redeemed.statusCode()).isEqualTo(200);
        return objectMapper.readTree(redeemed.body()).path("accessToken").asText();
    }
}
