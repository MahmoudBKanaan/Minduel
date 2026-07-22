package com.minduel.safety.domain;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Immutable moderation action issued from an authoritative case (KB §15).
 *
 * <p>Types: {@code INFORMATION}, {@code WARNING}, {@code RESTRICTION}, {@code SUSPENSION},
 * {@code PERMANENT_BAN}, each with start/end window and reason code.
 */
public record ModerationAction(
        UUID id,
        UUID caseId,
        UUID targetAccountId,
        String actionType,
        String reasonCode,
        Instant startsAt,
        Instant endsAt,
        UUID actorId,
        Instant createdAt) {

    public enum Type {
        INFORMATION,
        WARNING,
        RESTRICTION,
        SUSPENSION,
        PERMANENT_BAN;

        public static Type parse(String raw) {
            Objects.requireNonNull(raw, "actionType");
            return Type.valueOf(raw.strip().toUpperCase(Locale.ROOT));
        }

        public boolean isSignificantSanction() {
            return this == RESTRICTION || this == SUSPENSION || this == PERMANENT_BAN;
        }

        public boolean requiresEndAt() {
            return this == RESTRICTION || this == SUSPENSION;
        }

        public boolean forbidsEndAt() {
            return this == PERMANENT_BAN;
        }
    }

    private static final Set<String> TYPES = Set.of(
            "INFORMATION", "WARNING", "RESTRICTION", "SUSPENSION", "PERMANENT_BAN");

    public ModerationAction {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(caseId, "caseId");
        Objects.requireNonNull(targetAccountId, "targetAccountId");
        Objects.requireNonNull(actionType, "actionType");
        Objects.requireNonNull(reasonCode, "reasonCode");
        Objects.requireNonNull(startsAt, "startsAt");
        Objects.requireNonNull(actorId, "actorId");
        Objects.requireNonNull(createdAt, "createdAt");
        actionType = actionType.strip().toUpperCase(Locale.ROOT);
        if (!TYPES.contains(actionType)) {
            throw new IllegalArgumentException("unsupported moderation action");
        }
        if (reasonCode.isBlank() || reasonCode.length() > 60) {
            throw new IllegalArgumentException("reasonCode must contain 1..60 characters");
        }
        Type type = Type.parse(actionType);
        if (endsAt != null && endsAt.isBefore(startsAt)) {
            throw new IllegalArgumentException("endsAt cannot precede startsAt");
        }
        if (type.forbidsEndAt() && endsAt != null) {
            throw new IllegalArgumentException("permanent ban must not have endsAt");
        }
        if (type.requiresEndAt() && endsAt == null) {
            throw new IllegalArgumentException(type + " requires endsAt");
        }
    }

    public Type typeEnum() {
        return Type.parse(actionType);
    }

    public boolean isActiveAt(Instant instant) {
        Objects.requireNonNull(instant, "instant");
        if (instant.isBefore(startsAt)) {
            return false;
        }
        return endsAt == null || !instant.isAfter(endsAt);
    }

    public static ModerationAction issue(
            UUID id,
            UUID caseId,
            UUID targetAccountId,
            Type type,
            String reasonCode,
            Instant startsAt,
            Instant endsAt,
            UUID actorId,
            Instant createdAt) {
        Objects.requireNonNull(type, "type");
        return new ModerationAction(
                id,
                caseId,
                targetAccountId,
                type.name(),
                reasonCode,
                startsAt,
                endsAt,
                actorId,
                createdAt);
    }
}
