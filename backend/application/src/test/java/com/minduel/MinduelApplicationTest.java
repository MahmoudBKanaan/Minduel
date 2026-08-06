package com.minduel;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.DriverManager;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.Base64;
import javax.sql.DataSource;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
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
@Import(MinduelApplicationTest.LocalDependencyAdapters.class)
@org.springframework.test.context.bean.override.mockito.MockitoBean(
        types = {
            com.minduel.profile.application.port.AliasCryptoPort.class,
            com.minduel.profile.application.port.BlockContextAuthorisationPort.class,
            com.minduel.profile.application.port.PairReservationInvalidationPort.class,
            com.minduel.profile.application.port.ProfileAuditPort.class,
            com.minduel.profile.application.port.ProfileIdempotencyPort.class,
            com.minduel.profile.application.port.SeverePairExclusionPort.class,
            com.minduel.assessment.application.GetAffinitySummaryUseCase.class,
            com.minduel.assessment.application.port.RawResponseRetentionPort.class,
            com.minduel.assessment.application.port.ResearchRetentionConsentPort.class,
            com.minduel.catalogue.application.port.CatalogueCacheInvalidationPort.class,
            com.minduel.catalogue.application.port.RoundExistencePort.class,
            com.minduel.matchmaking.application.port.AccountEligibilityPort.class,
            com.minduel.matchmaking.application.port.AdultPolicyEligibilityPort.class,
            com.minduel.matchmaking.application.port.ApproximateVectorCandidatePort.class,
            com.minduel.matchmaking.application.port.AssessmentVectorPort.class,
            com.minduel.matchmaking.application.port.AtomicMatchReservationPort.class,
            com.minduel.matchmaking.application.port.BattleCreationPort.class,
            com.minduel.matchmaking.application.port.BattleQuestionSetPort.class,
            com.minduel.matchmaking.application.port.CancelIdempotencyPort.class,
            com.minduel.matchmaking.application.port.ChurnCooldownPort.class,
            com.minduel.matchmaking.application.port.CompetitionJoinabilityPort.class,
            com.minduel.matchmaking.application.port.CompetitionRecommendationPort.class,
            com.minduel.matchmaking.application.port.ContentBoundaryPort.class,
            com.minduel.matchmaking.application.port.ExactPartitionCandidatePort.class,
            com.minduel.matchmaking.application.port.JoinRateLimitPort.class,
            com.minduel.matchmaking.application.port.LiveContextPort.class,
            com.minduel.matchmaking.application.port.MatchEventPublisher.class,
            com.minduel.matchmaking.application.port.MatchingConsentPort.class,
            com.minduel.matchmaking.application.port.MatchmakingKillSwitchPort.class,
            com.minduel.matchmaking.application.port.MatchReservationStore.class,
            com.minduel.matchmaking.application.port.PairExclusionPort.class,
            com.minduel.matchmaking.application.port.PresencePort.class,
            com.minduel.matchmaking.application.port.ProtocolCompatibilityPort.class,
            com.minduel.matchmaking.application.port.QueueCleanupPort.class,
            com.minduel.matchmaking.application.port.QueueDepthPort.class,
            com.minduel.matchmaking.application.port.QueueMembershipPort.class,
            com.minduel.matchmaking.application.port.QueueRestorePort.class,
            com.minduel.matchmaking.application.port.RegionGroupPort.class,
            com.minduel.matchmaking.application.port.SessionValidationPort.class,
            com.minduel.battle.application.GetBattleSnapshotUseCase.class,
            com.minduel.battle.application.GetHistoryUseCase.class,
            com.minduel.battle.application.media.MediaAccountEligibilityPort.class,
            com.minduel.battle.application.port.BattleAggregatePort.class,
            com.minduel.battle.application.port.BattleCommandIdempotencyPort.class,
            com.minduel.battle.application.port.BattleCommandPersistencePort.class,
            com.minduel.battle.application.port.BattleDeadlineStore.class,
            com.minduel.battle.application.port.BattleQuestionPreparationPort.class,
            com.minduel.battle.application.port.CompetitionOptionsPort.class,
            com.minduel.battle.application.port.ProgressionAwardPort.class,
            com.minduel.battle.application.port.TimeoutCommandQueue.class,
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
        registry.add("minduel.authentication.issuer", () -> "minduel-local");
        registry.add("minduel.authentication.audience", () -> "minduel-android");
        registry.add("minduel.authentication.access-token-ttl", () -> "PT5M");
        registry.add("minduel.authentication.refresh-token-ttl", () -> "P30D");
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
        registry.add("minduel.features.controls.random-matching", () -> "true");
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

    @LocalServerPort
    private int serverPort;

    @Test
    void bootsCompleteContextAndTalksToEveryRequiredDependency() throws Exception {
        assertThat(new JdbcTemplate(dataSource).queryForObject("SELECT 1", Integer.class))
                .isEqualTo(1);
        assertThat(redisTemplate.getConnectionFactory().getConnection().ping()).isEqualTo("PONG");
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

    /** External identity verification is deliberately replaced by a rejecting local test adapter. */
    @TestConfiguration(proxyBeanMethods = false)
    static class LocalDependencyAdapters {
        @Bean
        com.minduel.identity.application.port.ProviderAssertionPort providerAssertionPort() {
            return (provider, assertion, nonce) -> {
                throw new IllegalArgumentException("synthetic context test does not accept external assertions");
            };
        }

        @Bean
        com.minduel.identity.application.port.IdentityCryptoPort identityCryptoPort() {
            return new com.minduel.identity.application.port.IdentityCryptoPort() {
                private final SecureRandom random = new SecureRandom();

                private byte[] digest(String value) {
                    try {
                        return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
                    } catch (java.security.NoSuchAlgorithmException ex) {
                        throw new IllegalStateException(ex);
                    }
                }

                public byte[] emailLookupHash(String value) {
                    return digest("lookup:" + value);
                }

                public byte[] encryptEmail(String value) {
                    return digest("ciphertext:" + value);
                }

                public byte[] hashToken(String value) {
                    return digest("token:" + value);
                }

                public String generateOpaqueToken() {
                    byte[] bytes = new byte[32];
                    random.nextBytes(bytes);
                    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
                }
            };
        }

        @Bean
        com.minduel.identity.application.port.IdentityRateLimitPort identityRateLimitPort() {
            return (email, ip) -> true;
        }

        @Bean
        com.minduel.identity.application.port.MagicLinkNotificationPort magicLinkNotificationPort() {
            return (email, language, token, nonce) -> {};
        }

        @Bean
        com.minduel.identity.application.port.PresenceInvalidationPort presenceInvalidationPort() {
            return (accountId, sessionId) -> {};
        }

        @Bean
        com.minduel.identity.application.port.LiveEligibilityRevocationPort liveEligibilityRevocationPort() {
            return accountId -> {};
        }

        @Bean
        com.minduel.identity.application.RedeemMagicLinkUseCase.AccountResolverByEmail accountResolverByEmail() {
            return (emailHash, now) -> java.util.Optional.empty();
        }

        @Bean
        com.minduel.identity.application.ListSessionsUseCase.CurrentSessionResolver currentSessionResolver() {
            return actor -> java.util.Optional.empty();
        }

        @Bean
        com.minduel.identity.application.TerminateSessionUseCase.RecentAuthenticationGate recentAuthenticationGate() {
            return (actor, now, window) -> false;
        }

        @Bean
        com.minduel.consent.application.port.ConsentChangedEventPort consentChangedEventPort() {
            return event -> {};
        }

        @Bean
        com.minduel.consent.application.port.AccountActivityPort accountActivityPort() {
            return accountId -> true;
        }

        @Bean
        com.minduel.consent.application.port.ConsentIdempotencyPort consentIdempotencyPort() {
            return new com.minduel.consent.application.port.ConsentIdempotencyPort() {
                public java.util.Optional<com.minduel.consent.application.RecordConsentResult> find(
                        java.util.UUID accountId, String operation, String key) {
                    return java.util.Optional.empty();
                }

                public void store(
                        java.util.UUID accountId,
                        String operation,
                        String key,
                        com.minduel.consent.application.RecordConsentResult result) {}
            };
        }

        @Bean
        com.minduel.assessment.application.port.AssessmentCompletionEventPort assessmentCompletionEventPort() {
            return event -> {};
        }

        @Bean
        com.minduel.battle.application.media.LiveKitCredentialSource liveKitCredentialSource() {
            return () -> new com.minduel.battle.application.media.LiveKitCredentialSource.LiveKitCredentials(
                    "devkey01",
                    LOCAL_SECRET,
                    URI.create("wss://" + liveKit.getHost() + ':' + liveKit.getMappedPort(7880)),
                    java.util.List.of(new com.minduel.battle.application.media.MediaGrantPort.IceServer(
                            java.util.List.of(URI.create("turn://127.0.0.1:3478")),
                            "synthetic-local-turn",
                            LOCAL_SECRET)));
        }
    }
}
