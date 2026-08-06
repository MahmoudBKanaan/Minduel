package com.minduel.common.context;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Immutable request actor identity for application use cases: account, session, roles, language
 * partition, protocol version and correlation id.
 */
public final class ActorContext {
    private final UUID accountId;
    private final UUID sessionId;
    private final Set<String> roles;
    private final String language;
    private final String protocolVersion;
    private final UUID correlationId;

    private ActorContext(
            UUID accountId,
            UUID sessionId,
            Set<String> roles,
            String language,
            String protocolVersion,
            UUID correlationId) {
        this.accountId = accountId;
        this.sessionId = sessionId;
        this.roles = roles;
        this.language = language;
        this.protocolVersion = protocolVersion;
        this.correlationId = correlationId;
    }

    /**
     * Authenticated actor for protected routes. Principal ({@code accountId}) and session are
     * required and non-null.
     */
    public static ActorContext authenticated(
            UUID accountId,
            UUID sessionId,
            Set<String> roles,
            String language,
            String protocolVersion,
            UUID correlationId) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(sessionId, "sessionId");
        return create(accountId, sessionId, roles, language, protocolVersion, correlationId);
    }

    /** Unauthenticated / public-route actor (no principal). */
    public static ActorContext anonymous(String language, String protocolVersion, UUID correlationId) {
        return create(null, null, Set.of(), language, protocolVersion, correlationId);
    }

    private static ActorContext create(
            UUID accountId,
            UUID sessionId,
            Set<String> roles,
            String language,
            String protocolVersion,
            UUID correlationId) {
        Objects.requireNonNull(language, "language");
        Objects.requireNonNull(protocolVersion, "protocolVersion");
        Objects.requireNonNull(correlationId, "correlationId");
        String lang = language.trim().toLowerCase(Locale.ROOT);
        if (!lang.equals("en") && !lang.equals("ar")) {
            throw new IllegalArgumentException("language must be en or ar");
        }
        String protocol = protocolVersion.trim();
        if (protocol.isEmpty() || protocol.length() > 64) {
            throw new IllegalArgumentException("protocolVersion must be 1..64 characters");
        }
        Set<String> normalizedRoles = normalizeRoles(roles);
        return new ActorContext(accountId, sessionId, normalizedRoles, lang, protocol, correlationId);
    }

    private static Set<String> normalizeRoles(Set<String> roles) {
        if (roles == null || roles.isEmpty()) {
            return Set.of();
        }
        Set<String> copy = new LinkedHashSet<>();
        for (String role : roles) {
            if (role == null || role.isBlank()) {
                throw new IllegalArgumentException("roles must not contain blank entries");
            }
            copy.add(role.trim());
        }
        return Collections.unmodifiableSet(copy);
    }

    public Optional<UUID> accountId() {
        return Optional.ofNullable(accountId);
    }

    public Optional<UUID> sessionId() {
        return Optional.ofNullable(sessionId);
    }

    public Set<String> roles() {
        return Set.copyOf(roles);
    }

    public String language() {
        return language;
    }

    public String protocolVersion() {
        return protocolVersion;
    }

    public UUID correlationId() {
        return correlationId;
    }

    public boolean isAuthenticated() {
        return accountId != null;
    }

    /**
     * Principal for authenticated routes. Never returns null; throws if the actor is anonymous.
     */
    public UUID requireAccountId() {
        if (accountId == null) {
            throw new IllegalStateException("Authenticated principal required");
        }
        return accountId;
    }

    public UUID requireSessionId() {
        if (sessionId == null) {
            throw new IllegalStateException("Authenticated session required");
        }
        return sessionId;
    }
}
