package com.minduel.config;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Fail-closed, production-shaped runtime configuration groups. */
public final class RuntimeProperties {
    private RuntimeProperties() {}

    @Validated
    @ConfigurationProperties(prefix = "minduel.database", ignoreUnknownFields = false)
    public record Database(
            @NotBlank String host,
            @Min(1) @Max(65535) int port,
            @NotBlank String name,

            @NotBlank @Pattern(regexp = "^jdbc:postgresql://[^\\s]+$") String jdbcUrl,

            @NotBlank String username,
            @NotBlank @Size(min = 12, max = 256) String password,
            boolean tls,
            boolean tlsRequired,
            @Min(1) @Max(100) int maximumPoolSize) {}

    @Validated
    @ConfigurationProperties(prefix = "minduel.redis", ignoreUnknownFields = false)
    public record Redis(
            @NotBlank String host,
            @Min(1) @Max(65535) int port,
            @NotBlank @Size(min = 12, max = 256) String password,
            boolean tls,
            @Min(0) @Max(15) int database) {}

    @Validated
    @ConfigurationProperties(prefix = "minduel.authentication", ignoreUnknownFields = false)
    public record Authentication(
            @NotBlank @Size(min = 32, max = 512) String signingKey,
            @NotBlank @Size(min = 43, max = 512) String refreshHmacKey,
            @NotBlank @Size(min = 43, max = 512) String identityHmacKey,
            @NotBlank @Size(min = 43, max = 512) String identityEncryptionKey,
            @NotBlank @Size(min = 43, max = 512) String localProviderKey,
            boolean localProviderEnabled,
            @NotBlank String issuer,
            @NotBlank String audience,
            @NotNull Duration accessTokenTtl,
            @NotNull Duration refreshTokenTtl,
            @NotNull Duration magicLinkTtl,
            @NotNull URI magicLinkBaseUrl) {
        @AssertTrue(message = "authentication token lifetimes must be positive and bounded") public boolean isTokenLifetimesSafe() {
            return positiveAtMost(accessTokenTtl, Duration.ofMinutes(10))
                    && positiveAtMost(refreshTokenTtl, Duration.ofDays(30))
                    && positiveAtMost(magicLinkTtl, Duration.ofMinutes(15));
        }

        @AssertTrue(message = "magic-link URL must be an absolute HTTP(S) URL")
        public boolean isMagicLinkUrlSafe() {
            return scheme(magicLinkBaseUrl, "http", "https");
        }
    }

    @Validated
    @ConfigurationProperties(prefix = "minduel.websocket", ignoreUnknownFields = false)
    public record WebSocket(
            @NotBlank @Pattern(regexp = "^/[^\\s]*$") String endpoint,
            @NotNull Duration heartbeatInterval,
            @Min(1024) @Max(1_048_576) int maximumMessageBytes) {
        @AssertTrue(message = "WebSocket heartbeat interval must be between 5 and 60 seconds") public boolean isHeartbeatSafe() {
            return positiveAtMost(heartbeatInterval, Duration.ofSeconds(60))
                    && heartbeatInterval.compareTo(Duration.ofSeconds(5)) >= 0;
        }
    }

    @Validated
    @ConfigurationProperties(prefix = "minduel.livekit", ignoreUnknownFields = false)
    public record LiveKit(
            @NotNull URI controlUrl,
            @NotNull URI signalingUrl,
            @NotBlank @Size(min = 8, max = 128) String apiKey,
            @NotBlank @Size(min = 32, max = 512) String apiSecret) {
        @AssertTrue(message = "LiveKit URLs must use safe control and signaling schemes") public boolean isUrlsSafe() {
            return scheme(controlUrl, "http", "https") && scheme(signalingUrl, "ws", "wss");
        }
    }

    @Validated
    @ConfigurationProperties(prefix = "minduel.turn", ignoreUnknownFields = false)
    public record Turn(
            @NotEmpty List<@NotNull URI> urls,
            @NotBlank @Size(max = 128) String username,
            @NotBlank @Size(min = 16, max = 512) String password) {
        public Turn {
            urls = urls == null ? List.of() : List.copyOf(urls);
        }

        @AssertTrue(message = "TURN URLs must use turn or turns schemes") public boolean isUrlsSafe() {
            return !urls.isEmpty() && urls.stream().allMatch(RuntimeProperties::safeTurnUrl);
        }
    }

    @Validated
    @ConfigurationProperties(prefix = "minduel.mail", ignoreUnknownFields = false)
    public record Mail(
            @NotBlank String host,
            @Min(1) @Max(65535) int port,
            @NotBlank @Email String from,
            boolean startTls,
            @NotNull Duration connectionTimeout) {
        @AssertTrue(message = "mail connection timeout must be positive and at most 30 seconds") public boolean isTimeoutSafe() {
            return positiveAtMost(connectionTimeout, Duration.ofSeconds(30));
        }
    }

    @Validated
    @ConfigurationProperties(prefix = "minduel.features", ignoreUnknownFields = false)
    public record FeatureFlags(
            boolean publicRegistrationEnabled,
            boolean randomMatchingEnabled,
            boolean competitionQueueEnabled,
            boolean liveAudioEnabled,
            boolean progressionEnabled,
            boolean assessmentEnabled,
            boolean notificationDeliveryEnabled,
            boolean adminMutationsEnabled,
            boolean outboxDispatchEnabled) {}

    @Validated
    @ConfigurationProperties(prefix = "minduel.origins", ignoreUnknownFields = false)
    public record Origins(@NotEmpty List<@NotNull URI> allowed) {
        public Origins {
            allowed = allowed == null ? List.of() : List.copyOf(allowed);
        }

        @AssertTrue(message = "origins must be exact HTTP(S) origins without credentials or paths")
        public boolean isOriginsExact() {
            return !allowed.isEmpty() && allowed.stream().allMatch(RuntimeProperties::exactHttpOrigin);
        }
    }

    @Validated
    @ConfigurationProperties(prefix = "minduel.admin", ignoreUnknownFields = false)
    public record Admin(
            @NotNull URI origin,
            boolean localProviderEnabled,
            @NotBlank @Size(min = 43, max = 512) String localProviderKey,
            @NotNull URI localIssuer,
            @NotNull Duration inactivityTimeout,
            @NotNull Duration absoluteTimeout,
            @NotNull Duration stepUpTtl) {
        @AssertTrue(message = "admin origin must be an exact HTTP(S) origin")
        public boolean isOriginSafe() {
            return exactHttpOrigin(origin);
        }

        @AssertTrue(message = "admin local issuer must be an absolute HTTPS URL") public boolean isIssuerSafe() {
            return scheme(localIssuer, "https");
        }

        @AssertTrue(message = "admin session timeouts must be positive and bounded") public boolean isTimeoutsSafe() {
            return positiveAtMost(inactivityTimeout, Duration.ofHours(1))
                    && positiveAtMost(absoluteTimeout, Duration.ofHours(12))
                    && absoluteTimeout.compareTo(inactivityTimeout) >= 0
                    && positiveAtMost(stepUpTtl, Duration.ofMinutes(15));
        }
    }

    @Validated
    @ConfigurationProperties(prefix = "minduel.limits", ignoreUnknownFields = false)
    public record OperationalLimits(
            @Min(1024) @Max(1_048_576) int requestBodyBytes,
            @Min(1) @Max(1000) int requestsPerMinute,
            @Min(1) @Max(100_000) int maximumQueueDepth,
            @Min(1) @Max(100_000) int maximumActiveRooms,
            @NotNull Duration maximumMediaSessionDuration,
            @NotNull Duration shutdownTimeout) {
        @AssertTrue(message = "shutdown timeout must be positive and at most five minutes") public boolean isShutdownTimeoutSafe() {
            return positiveAtMost(shutdownTimeout, Duration.ofMinutes(5));
        }

        @AssertTrue(message = "media session duration must be positive and at most two hours") public boolean isMediaSessionDurationSafe() {
            return positiveAtMost(maximumMediaSessionDuration, Duration.ofHours(2));
        }
    }

    private static boolean positiveAtMost(Duration value, Duration maximum) {
        return value != null && !value.isZero() && !value.isNegative() && value.compareTo(maximum) <= 0;
    }

    private static boolean scheme(URI uri, String... schemes) {
        if (uri == null || uri.getScheme() == null || uri.getHost() == null || uri.getUserInfo() != null) {
            return false;
        }
        for (String scheme : schemes) {
            if (scheme.equalsIgnoreCase(uri.getScheme())) {
                return true;
            }
        }
        return false;
    }

    private static boolean safeTurnUrl(URI uri) {
        if (uri == null
                || uri.getScheme() == null
                || !(uri.getScheme().equalsIgnoreCase("turn") || uri.getScheme().equalsIgnoreCase("turns")))
            return false;
        // RFC 7065 TURN URIs are commonly opaque (`turn:host:3478?transport=udp`), so
        // URI#getHost is null even though the address is valid. Reparse only the scheme-specific
        // portion as an authority to retain host/user-info validation without changing the
        // client-facing standard ICE URL.
        try {
            URI authority = uri.isOpaque() ? URI.create("turn://" + uri.getRawSchemeSpecificPart()) : uri;
            return authority.getHost() != null && authority.getUserInfo() == null;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    private static boolean exactHttpOrigin(URI uri) {
        return scheme(uri, "http", "https")
                && (uri.getPath() == null || uri.getPath().isEmpty())
                && uri.getQuery() == null
                && uri.getFragment() == null;
    }
}
