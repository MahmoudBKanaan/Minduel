package com.minduel.safety.domain;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Versioned moderation workflow aggregate (KB §15).
 *
 * <p>States: {@code OPEN → TRIAGED → IN_REVIEW → ACTIONED → APPEALED → CLOSED} with optimistic
 * {@code version} for concurrent case updates.
 */
public record ModerationCase(
        UUID id,
        UUID primaryReportId,
        UUID assignedTo,
        String state,
        String priority,
        long version,
        Instant openedAt,
        Instant dueAt,
        Instant closedAt) {

    public enum State {
        OPEN,
        TRIAGED,
        IN_REVIEW,
        ACTIONED,
        APPEALED,
        CLOSED;

        public static State parse(String raw) {
            Objects.requireNonNull(raw, "state");
            return State.valueOf(raw.strip().toUpperCase(Locale.ROOT));
        }

        public boolean isTerminal() {
            return this == CLOSED;
        }
    }

    public enum Priority {
        LOW,
        MEDIUM,
        HIGH,
        CRITICAL;

        public static Priority parse(String raw) {
            Objects.requireNonNull(raw, "priority");
            return Priority.valueOf(raw.strip().toUpperCase(Locale.ROOT));
        }
    }

    private static final Set<String> STATES = Set.of(
            "OPEN", "TRIAGED", "IN_REVIEW", "ACTIONED", "APPEALED", "CLOSED");
    private static final Set<String> PRIORITIES = Set.of("LOW", "MEDIUM", "HIGH", "CRITICAL");

    public ModerationCase {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(primaryReportId, "primaryReportId");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(priority, "priority");
        Objects.requireNonNull(openedAt, "openedAt");
        Objects.requireNonNull(dueAt, "dueAt");
        state = state.strip().toUpperCase(Locale.ROOT);
        priority = priority.strip().toUpperCase(Locale.ROOT);
        if (!STATES.contains(state) || !PRIORITIES.contains(priority)) {
            throw new IllegalArgumentException("unsupported case state or priority");
        }
        if (version < 0 || dueAt.isBefore(openedAt)) {
            throw new IllegalArgumentException("invalid case version or due time");
        }
        boolean terminal = state.equals("CLOSED");
        if (terminal != (closedAt != null) || (closedAt != null && closedAt.isBefore(openedAt))) {
            throw new IllegalArgumentException("closedAt must agree with CLOSED state");
        }
    }

    public State stateEnum() {
        return State.parse(state);
    }

    public Priority priorityEnum() {
        return Priority.parse(priority);
    }

    public static ModerationCase open(
            UUID id,
            UUID primaryReportId,
            Priority priority,
            Instant openedAt,
            Instant dueAt) {
        Objects.requireNonNull(priority, "priority");
        return new ModerationCase(
                id, primaryReportId, null, State.OPEN.name(), priority.name(), 0L, openedAt, dueAt, null);
    }

    /**
     * Optimistic transition: increments version and applies next state rules.
     *
     * @param expectedVersion must match current {@link #version()}
     */
    public ModerationCase transition(
            long expectedVersion, State next, UUID nextAssignee, Instant nextDueAt, Instant now) {
        Objects.requireNonNull(next, "next");
        Objects.requireNonNull(now, "now");
        if (expectedVersion != version) {
            throw new IllegalStateException("optimistic version mismatch");
        }
        if (!isLegalTransition(stateEnum(), next)) {
            throw new IllegalArgumentException(
                    "illegal moderation case transition: " + state + " → " + next);
        }
        Instant due = nextDueAt != null ? nextDueAt : dueAt;
        Instant closed = next == State.CLOSED ? now : null;
        return new ModerationCase(
                id,
                primaryReportId,
                nextAssignee != null ? nextAssignee : assignedTo,
                next.name(),
                priority,
                version + 1,
                openedAt,
                due,
                closed);
    }

    public static boolean isLegalTransition(State from, State to) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        return switch (from) {
            case OPEN -> to == State.TRIAGED || to == State.CLOSED;
            case TRIAGED -> to == State.IN_REVIEW || to == State.CLOSED;
            case IN_REVIEW -> to == State.ACTIONED || to == State.CLOSED;
            case ACTIONED -> to == State.APPEALED || to == State.CLOSED;
            case APPEALED -> to == State.IN_REVIEW || to == State.CLOSED;
            case CLOSED -> false;
        };
    }
}
