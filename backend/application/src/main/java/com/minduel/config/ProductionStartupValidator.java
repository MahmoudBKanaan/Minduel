package com.minduel.config;

import java.util.Locale;
import java.util.Set;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;

/**
 * Fails production startup when required TLS, secrets, KMS, media credentials or algorithm versions
 * are missing or unsupported (KB commercial / security gates).
 */
@Component
@Profile("production")
public final class ProductionStartupValidator implements ApplicationRunner {
    private static final Set<String> SUPPORTED_ALGORITHM_VERSIONS = Set.of("v1");
    private final MinduelProperties properties;
    private final String instanceId;

    public ProductionStartupValidator(MinduelProperties properties) {
        this(properties, "test-instance");
    }

    @Autowired
    public ProductionStartupValidator(
            MinduelProperties properties,
            @Value("${MINDUEL_INSTANCE_ID:}") String instanceId) {
        this.properties = properties;
        this.instanceId = instanceId;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        validate();
    }

    void validate() {
        if (!StringUtils.hasText(instanceId) || "unknown-instance".equals(instanceId)) {
            throw new IllegalStateException("Missing production instance id");
        }
        requireSecret("database password", properties.database().password());
        requireSecret("Redis password", properties.redis().password());
        requireSecret("authentication signing key", properties.auth().signingKey());
        requireSecret("KMS key id", properties.security().kmsKeyId());
        requireSecret("LiveKit secret", properties.media().liveKitSecret());

        rejectLocalhost("server", properties.server().host());
        rejectLocalhost("database", properties.database().host());
        rejectLocalhost("Redis", properties.redis().host());
        rejectLocalhost("media", properties.media().host());

        if (!properties.server().tls()) {
            throw new IllegalStateException("Server TLS must be enabled in production");
        }
        if (!properties.database().tls()) {
            throw new IllegalStateException("Database TLS must be enabled in production");
        }
        if (!properties.redis().tls()) {
            throw new IllegalStateException("Redis TLS must be enabled in production");
        }
        if (!properties.media().tls()) {
            throw new IllegalStateException("Media TLS must be enabled in production");
        }
        if (!properties.security().tlsRequired()) {
            throw new IllegalStateException("security.tls-required must be true in production");
        }
        if (!StringUtils.hasText(properties.redis().password())) {
            throw new IllegalStateException("Redis authentication is required in production");
        }
        if (properties.media().recordingEnabled()) {
            throw new IllegalStateException("Media recording is prohibited");
        }

        if (properties.notification().enabled()) {
            if ("disabled".equalsIgnoreCase(properties.notification().provider())) {
                throw new IllegalStateException(
                        "Notification provider must not be disabled when notifications are enabled");
            }
            requireSecret("notification credentials", properties.notification().credentials());
        }

        requireSupported("auth", properties.auth().algorithmVersion());
        requireSupported("queue", properties.queue().algorithmVersion());
        requireSupported("battle", properties.battle().algorithmVersion());

        if (properties.auth().accessTokenTtl() == null
                || properties.auth().accessTokenTtl().isZero()
                || properties.auth().accessTokenTtl().isNegative()
                || properties.auth().accessTokenTtl().compareTo(java.time.Duration.ofMinutes(10)) > 0) {
            throw new IllegalStateException("accessTokenTtl must be positive and <= 10 minutes");
        }
        if (properties.auth().refreshSessionTtl() == null
                || properties.auth().refreshSessionTtl().isZero()
                || properties.auth().refreshSessionTtl().isNegative()
                || properties.auth().refreshSessionTtl().compareTo(java.time.Duration.ofDays(30)) > 0) {
            throw new IllegalStateException("refreshSessionTtl must be positive and <= 30 days");
        }
        if (!properties.auth().rotateRefreshOnEveryRefresh()) {
            throw new IllegalStateException("rotateRefreshOnEveryRefresh must be enabled in production");
        }
    }

    private static void requireSecret(String name, String value) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalStateException("Missing production " + name);
        }
    }

    private static void rejectLocalhost(String name, String host) {
        String normalized = host.toLowerCase(Locale.ROOT);
        if (normalized.equals("localhost")
                || normalized.equals("127.0.0.1")
                || normalized.equals("::1")) {
            throw new IllegalStateException(name + " host must not be localhost in production");
        }
    }

    private static void requireSupported(String name, String version) {
        if (!SUPPORTED_ALGORITHM_VERSIONS.contains(version)) {
            throw new IllegalStateException("Unsupported " + name + " algorithm version: " + version);
        }
    }
}
