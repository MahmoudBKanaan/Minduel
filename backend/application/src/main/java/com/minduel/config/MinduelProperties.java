package com.minduel.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "minduel")
public record MinduelProperties(
        @NotNull @Valid Server server,
        @NotNull @Valid Database database,
        @NotNull @Valid Redis redis,
        @NotNull @Valid Auth auth,
        @NotNull @Valid Queue queue,
        @NotNull @Valid Battle battle,
        @NotNull @Valid Media media,
        @NotNull @Valid Security security,
        @NotNull @Valid Retention retention,
        @NotNull @Valid Notification notification,
        @NotNull @Valid Feature feature) {

    public record Server(
            @NotBlank String host, @Min(1) @Max(65535) int port, boolean tls) {}

    public record Database(
            @NotBlank String host,
            @Min(1) @Max(65535) int port,
            @NotBlank String name,
            @NotBlank String username,
            String password,
            boolean tls) {}

    public record Redis(
            @NotBlank String host, @Min(1) @Max(65535) int port, String password, boolean tls) {}

    public record Auth(
            String signingKey,
            @NotBlank String algorithmVersion,
            /** Access-token lifetime; production maximum is 10 minutes. */
            @NotNull Duration accessTokenTtl,
            /** Refresh-session lifetime; production maximum is 30 days. */
            @NotNull Duration refreshSessionTtl,
            /** When true, every successful refresh rotates the refresh token. */
            boolean rotateRefreshOnEveryRefresh) {}

    public record Queue(
            @NotBlank String algorithmVersion, @NotNull Duration maximumWait) {}

    public record Battle(@NotBlank String algorithmVersion) {}

    public record Media(
            @NotBlank String host,
            boolean tls,
            boolean recordingEnabled,
            /** LiveKit API secret (or equivalent media-plane credential). */
            String liveKitSecret) {}

    public record Security(
            boolean tlsRequired,
            /** Managed KMS key id / ARN for envelope encryption. */
            String kmsKeyId) {}

    public record Retention(
            @NotNull Duration sessionData, @NotNull Duration auditData) {}

    public record Notification(
            boolean enabled,
            @NotBlank String provider,
            /** Provider credentials when enabled. */
            String credentials) {}

    public record Feature(@NotNull Map<String, Boolean> controls) {
        public Feature {
            controls = Map.copyOf(controls);
        }
    }
}
