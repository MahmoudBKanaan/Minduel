package com.minduel.battle.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Service;

/** Low-cardinality operational metrics for grants, rooms, disconnects, and cleanup. */
@Service
public final class MediaOperationalMetricService {
    public static final String GRANT_ISSUANCE = "media.grant.issuance";
    public static final String ROOM_CREATION = "media.room.creation";
    public static final String ROOM_CLEANUP = "media.room.cleanup";
    public static final String PARTICIPANT_DISCONNECT = "media.participant.disconnect";
    public static final String SESSION_DURATION = "media.session.duration";
    public static final String ACTIVE_ROOMS = "media.rooms.active";

    private final MeterRegistry registry;
    private final AtomicInteger activeRooms = new AtomicInteger();

    public MediaOperationalMetricService(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
        Gauge.builder(ACTIVE_ROOMS, activeRooms, AtomicInteger::get)
                .description("Currently tracked self-hosted LiveKit rooms")
                .register(registry);
    }

    public void grantIssuance(String outcome) {
        counter(GRANT_ISSUANCE, outcome).increment();
    }

    public void roomCreation(String outcome) {
        counter(ROOM_CREATION, outcome).increment();
    }

    public void roomCleanup(String outcome) {
        counter(ROOM_CLEANUP, outcome).increment();
    }

    public void participantDisconnect(String reason) {
        Counter.builder(PARTICIPANT_DISCONNECT)
                .tag("reason", safeReason(reason))
                .register(registry)
                .increment();
    }

    public void sessionDuration(Duration duration) {
        if (duration != null && !duration.isNegative()) {
            Timer.builder(SESSION_DURATION)
                    .description("Duration of locally managed media rooms")
                    .register(registry)
                    .record(duration);
        }
    }

    public void activeRooms(int count) {
        activeRooms.set(Math.max(0, count));
    }

    private Counter counter(String name, String outcome) {
        return Counter.builder(name).tag("outcome", safeOutcome(outcome)).register(registry);
    }

    private static String safeOutcome(String value) {
        return switch (value == null ? "" : value) {
            case "success", "rejected_capacity", "rejected_kill_switch", "rejected_expired", "failure" -> value;
            default -> "failure";
        };
    }

    private static String safeReason(String value) {
        return switch (value == null ? "" : value) {
            case "participant_left", "revoked", "room_finished", "session_expired" -> value;
            default -> "unknown";
        };
    }

    public static MediaOperationalMetricService inMemory() {
        return new MediaOperationalMetricService(new SimpleMeterRegistry());
    }
}
