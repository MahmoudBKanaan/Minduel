package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Production profile startup gates: missing TLS, KMS, Redis auth, database TLS, LiveKit secret,
 * notification credentials or unsupported versions must fail startup.
 */
final class ProductionStartupValidatorTest {

    @Test
    void acceptsSecureSupportedProductionConfiguration() {
        assertDoesNotThrow(() -> new ProductionStartupValidator(valid()).validate());
    }

    @Test
    void failsWhenServerTlsDisabled() {
        MinduelProperties props = withServer(valid(), new MinduelProperties.Server("api.example", 8443, false));
        IllegalStateException ex =
                assertThrows(IllegalStateException.class, () -> new ProductionStartupValidator(props).validate());
        assertTrue(ex.getMessage().toLowerCase().contains("tls"));
    }

    @Test
    void failsWhenDatabaseTlsDisabled() {
        MinduelProperties.Database db =
                new MinduelProperties.Database("db.example", 5432, "minduel", "minduel", "secret", false);
        MinduelProperties props = withDatabase(valid(), db);
        IllegalStateException ex =
                assertThrows(IllegalStateException.class, () -> new ProductionStartupValidator(props).validate());
        assertTrue(ex.getMessage().toLowerCase().contains("database"));
    }

    @Test
    void failsWhenRedisAuthMissing() {
        MinduelProperties.Redis redis = new MinduelProperties.Redis("redis.example", 6379, "", true);
        MinduelProperties props = withRedis(valid(), redis);
        IllegalStateException ex =
                assertThrows(IllegalStateException.class, () -> new ProductionStartupValidator(props).validate());
        assertTrue(ex.getMessage().toLowerCase().contains("redis"));
    }

    @Test
    void failsWhenRedisTlsDisabled() {
        MinduelProperties.Redis redis = new MinduelProperties.Redis("redis.example", 6379, "secret", false);
        MinduelProperties props = withRedis(valid(), redis);
        IllegalStateException ex =
                assertThrows(IllegalStateException.class, () -> new ProductionStartupValidator(props).validate());
        assertTrue(ex.getMessage().toLowerCase().contains("redis"));
    }

    @Test
    void failsWhenKmsKeyMissing() {
        MinduelProperties.Security security = new MinduelProperties.Security(true, "");
        MinduelProperties props = withSecurity(valid(), security);
        IllegalStateException ex =
                assertThrows(IllegalStateException.class, () -> new ProductionStartupValidator(props).validate());
        assertTrue(ex.getMessage().toLowerCase().contains("kms"));
    }

    @Test
    void failsWhenLiveKitSecretMissing() {
        MinduelProperties.Media media = new MinduelProperties.Media("media.example", true, false, "");
        MinduelProperties props = withMedia(valid(), media);
        IllegalStateException ex =
                assertThrows(IllegalStateException.class, () -> new ProductionStartupValidator(props).validate());
        assertTrue(ex.getMessage().toLowerCase().contains("livekit"));
    }

    @Test
    void failsWhenNotificationEnabledWithoutCredentials() {
        MinduelProperties.Notification notification =
                new MinduelProperties.Notification(true, "fcm", "");
        MinduelProperties props = withNotification(valid(), notification);
        IllegalStateException ex =
                assertThrows(IllegalStateException.class, () -> new ProductionStartupValidator(props).validate());
        assertTrue(ex.getMessage().toLowerCase().contains("notification"));
    }

    @Test
    void failsWhenNotificationEnabledWithDisabledProvider() {
        MinduelProperties.Notification notification =
                new MinduelProperties.Notification(true, "disabled", "creds");
        MinduelProperties props = withNotification(valid(), notification);
        assertThrows(IllegalStateException.class, () -> new ProductionStartupValidator(props).validate());
    }

    @Test
    void failsForUnsupportedAlgorithmVersions() {
        MinduelProperties.Auth auth = new MinduelProperties.Auth(
                "secret", "v2", Duration.ofMinutes(10), Duration.ofDays(30), true);
        assertThrows(
                IllegalStateException.class,
                () -> new ProductionStartupValidator(withAuth(valid(), auth)).validate());

        MinduelProperties.Queue queue = new MinduelProperties.Queue("v9", Duration.ofMinutes(2));
        assertThrows(
                IllegalStateException.class,
                () -> new ProductionStartupValidator(withQueue(valid(), queue)).validate());

        MinduelProperties.Battle battle = new MinduelProperties.Battle("legacy");
        assertThrows(
                IllegalStateException.class,
                () -> new ProductionStartupValidator(withBattle(valid(), battle)).validate());
    }

    @Test
    void failsWhenTlsRequiredFlagOffOrRecordingEnabled() {
        assertThrows(
                IllegalStateException.class,
                () -> new ProductionStartupValidator(
                                withSecurity(valid(), new MinduelProperties.Security(false, "kms-1")))
                        .validate());
        assertThrows(
                IllegalStateException.class,
                () -> new ProductionStartupValidator(withMedia(
                                valid(), new MinduelProperties.Media("media.example", true, true, "lk-secret")))
                        .validate());
    }

    @Test
    void failsWhenAuthSigningKeyMissing() {
        assertThrows(
                IllegalStateException.class,
                () -> new ProductionStartupValidator(
                                withAuth(
                                        valid(),
                                        new MinduelProperties.Auth(
                                                "", "v1", Duration.ofMinutes(10), Duration.ofDays(30), true)))
                        .validate());
    }

    @Test
    void failsWhenTokenLifetimesOrRotationPolicyInvalid() {
        assertThrows(
                IllegalStateException.class,
                () -> new ProductionStartupValidator(withAuth(
                                valid(),
                                new MinduelProperties.Auth(
                                        "secret", "v1", Duration.ofMinutes(30), Duration.ofDays(30), true)))
                        .validate());
        assertThrows(
                IllegalStateException.class,
                () -> new ProductionStartupValidator(withAuth(
                                valid(),
                                new MinduelProperties.Auth(
                                        "secret", "v1", Duration.ofMinutes(10), Duration.ofDays(60), true)))
                        .validate());
        assertThrows(
                IllegalStateException.class,
                () -> new ProductionStartupValidator(withAuth(
                                valid(),
                                new MinduelProperties.Auth(
                                        "secret", "v1", Duration.ofMinutes(10), Duration.ofDays(30), false)))
                        .validate());
    }

    private static MinduelProperties valid() {
        return new MinduelProperties(
                new MinduelProperties.Server("api.example", 8443, true),
                new MinduelProperties.Database("db.example", 5432, "minduel", "minduel", "secret", true),
                new MinduelProperties.Redis("redis.example", 6379, "secret", true),
                new MinduelProperties.Auth("secret", "v1", Duration.ofMinutes(10), Duration.ofDays(30), true),
                new MinduelProperties.Queue("v1", Duration.ofMinutes(2)),
                new MinduelProperties.Battle("v1"),
                new MinduelProperties.Media("media.example", true, false, "livekit-secret"),
                new MinduelProperties.Security(true, "kms-key-1"),
                new MinduelProperties.Retention(Duration.ofDays(1), Duration.ofDays(365)),
                new MinduelProperties.Notification(false, "disabled", ""),
                new MinduelProperties.Feature(Map.of()));
    }

    private static MinduelProperties withServer(MinduelProperties s, MinduelProperties.Server server) {
        return new MinduelProperties(
                server,
                s.database(),
                s.redis(),
                s.auth(),
                s.queue(),
                s.battle(),
                s.media(),
                s.security(),
                s.retention(),
                s.notification(),
                s.feature());
    }

    private static MinduelProperties withDatabase(MinduelProperties s, MinduelProperties.Database database) {
        return new MinduelProperties(
                s.server(),
                database,
                s.redis(),
                s.auth(),
                s.queue(),
                s.battle(),
                s.media(),
                s.security(),
                s.retention(),
                s.notification(),
                s.feature());
    }

    private static MinduelProperties withRedis(MinduelProperties s, MinduelProperties.Redis redis) {
        return new MinduelProperties(
                s.server(),
                s.database(),
                redis,
                s.auth(),
                s.queue(),
                s.battle(),
                s.media(),
                s.security(),
                s.retention(),
                s.notification(),
                s.feature());
    }

    private static MinduelProperties withAuth(MinduelProperties s, MinduelProperties.Auth auth) {
        return new MinduelProperties(
                s.server(),
                s.database(),
                s.redis(),
                auth,
                s.queue(),
                s.battle(),
                s.media(),
                s.security(),
                s.retention(),
                s.notification(),
                s.feature());
    }

    private static MinduelProperties withQueue(MinduelProperties s, MinduelProperties.Queue queue) {
        return new MinduelProperties(
                s.server(),
                s.database(),
                s.redis(),
                s.auth(),
                queue,
                s.battle(),
                s.media(),
                s.security(),
                s.retention(),
                s.notification(),
                s.feature());
    }

    private static MinduelProperties withBattle(MinduelProperties s, MinduelProperties.Battle battle) {
        return new MinduelProperties(
                s.server(),
                s.database(),
                s.redis(),
                s.auth(),
                s.queue(),
                battle,
                s.media(),
                s.security(),
                s.retention(),
                s.notification(),
                s.feature());
    }

    private static MinduelProperties withMedia(MinduelProperties s, MinduelProperties.Media media) {
        return new MinduelProperties(
                s.server(),
                s.database(),
                s.redis(),
                s.auth(),
                s.queue(),
                s.battle(),
                media,
                s.security(),
                s.retention(),
                s.notification(),
                s.feature());
    }

    private static MinduelProperties withSecurity(MinduelProperties s, MinduelProperties.Security security) {
        return new MinduelProperties(
                s.server(),
                s.database(),
                s.redis(),
                s.auth(),
                s.queue(),
                s.battle(),
                s.media(),
                security,
                s.retention(),
                s.notification(),
                s.feature());
    }

    private static MinduelProperties withNotification(
            MinduelProperties s, MinduelProperties.Notification notification) {
        return new MinduelProperties(
                s.server(),
                s.database(),
                s.redis(),
                s.auth(),
                s.queue(),
                s.battle(),
                s.media(),
                s.security(),
                s.retention(),
                notification,
                s.feature());
    }
}
