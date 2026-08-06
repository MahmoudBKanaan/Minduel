package com.minduel.common.feature;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Authoritative graceful-degradation order (KB §18.2). Safety, account security and active battle
 * integrity are never candidates for ordinary load shedding.
 */
public final class DegradationPolicy {
    public enum Capability {
        OPTIONAL_ANALYTICS(10, Action.DISABLE, Preservation.NONE, true),
        EXPENSIVE_CANVAS_ASSETS_AND_ACTIVITY_INDICATORS(20, Action.DISABLE, Preservation.NONE, true),
        NEW_RANDOM_MATCHING(30, Action.PAUSE_NEW, Preservation.ACTIVE_BATTLES, true),
        NEW_COMPETITION_QUEUES(40, Action.PAUSE_NEW, Preservation.ACTIVE_BATTLES, true),
        NEW_MEDIA_ROOMS(50, Action.LIMIT_NEW, Preservation.EXISTING_MEDIA_ROOMS, true),
        PROGRESSION_APPLICATION(60, Action.QUEUE_DURABLE_PENDING, Preservation.FINAL_RESULTS, true),
        PEER_SCORING(100, Action.EXPLICIT_KILL_SWITCH_ONLY, Preservation.AFFECTED_BATTLES_SAFE_STATE, false),
        AUTHENTICATION(1_000, Action.PRESERVE, Preservation.HIGHEST_PRIORITY, false),
        ACCOUNT_SECURITY(1_000, Action.PRESERVE, Preservation.HIGHEST_PRIORITY, false),
        REPORT(1_000, Action.PRESERVE, Preservation.HIGHEST_PRIORITY, false),
        BLOCK(1_000, Action.PRESERVE, Preservation.HIGHEST_PRIORITY, false);

        private final int disablePriority;
        private final Action action;
        private final Preservation preservation;
        private final boolean automaticDegradationCandidate;

        Capability(
                int disablePriority, Action action, Preservation preservation, boolean automaticDegradationCandidate) {
            this.disablePriority = disablePriority;
            this.action = action;
            this.preservation = preservation;
            this.automaticDegradationCandidate = automaticDegradationCandidate;
        }

        public int disablePriority() {
            return disablePriority;
        }

        public Action action() {
            return action;
        }

        public Preservation preservation() {
            return preservation;
        }

        public boolean automaticDegradationCandidate() {
            return automaticDegradationCandidate;
        }
    }

    public enum Action {
        DISABLE,
        PAUSE_NEW,
        LIMIT_NEW,
        QUEUE_DURABLE_PENDING,
        EXPLICIT_KILL_SWITCH_ONLY,
        PRESERVE
    }

    public enum Preservation {
        NONE,
        ACTIVE_BATTLES,
        EXISTING_MEDIA_ROOMS,
        FINAL_RESULTS,
        AFFECTED_BATTLES_SAFE_STATE,
        HIGHEST_PRIORITY
    }

    private static final List<Capability> ORDER = List.of(Capability.values()).stream()
            .filter(Capability::automaticDegradationCandidate)
            .sorted(Comparator.comparingInt(Capability::disablePriority))
            .toList();

    public List<Capability> orderedDisableCandidates() {
        return List.copyOf(ORDER);
    }

    public Optional<Capability> nextToDisable(Set<Capability> alreadyDisabled) {
        Objects.requireNonNull(alreadyDisabled, "alreadyDisabled");
        return ORDER.stream()
                .filter(capability -> !alreadyDisabled.contains(capability))
                .findFirst();
    }

    public boolean mustDisableBefore(Capability first, Capability second) {
        Objects.requireNonNull(first, "first");
        Objects.requireNonNull(second, "second");
        return first.disablePriority() < second.disablePriority();
    }

    public boolean requiresExplicitKillSwitch(Capability capability) {
        return Objects.requireNonNull(capability, "capability").action() == Action.EXPLICIT_KILL_SWITCH_ONLY;
    }

    public boolean isHighestPriorityProtected(Capability capability) {
        return Objects.requireNonNull(capability, "capability").preservation() == Preservation.HIGHEST_PRIORITY;
    }
}
