package com.minduel.matchmaking.application;

import com.minduel.matchmaking.application.port.LiveContextPort;
import com.minduel.matchmaking.application.port.MatchEventPublisher;
import com.minduel.matchmaking.application.port.MatchReservationStore;
import com.minduel.matchmaking.application.port.QueueRestorePort;
import com.minduel.matchmaking.domain.MatchReservation;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Expires stale match acceptance leases (KB §11.6).
 *
 * <p>For each due RESERVED lease: mark EXPIRED, clear RESERVATION live contexts, restore eligible
 * participants according to cooldown policy, and publish {@code MATCH_RELEASED}.
 */
@Service
public class MatchLeaseExpiryJob {
    public static final String REASON_LEASE_EXPIRED = "LEASE_EXPIRED";

    private final MatchReservationStore reservations;
    private final LiveContextPort liveContexts;
    private final QueueRestorePort queueRestore;
    private final MatchEventPublisher events;
    private final Clock clock;

    public MatchLeaseExpiryJob(
            MatchReservationStore reservations,
            LiveContextPort liveContexts,
            QueueRestorePort queueRestore,
            MatchEventPublisher events,
            Clock clock) {
        this.reservations = Objects.requireNonNull(reservations, "reservations");
        this.liveContexts = Objects.requireNonNull(liveContexts, "liveContexts");
        this.queueRestore = Objects.requireNonNull(queueRestore, "queueRestore");
        this.events = Objects.requireNonNull(events, "events");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record ExpiryReport(int expiredCount, List<UUID> matchIds, Instant ranAt) {
        public ExpiryReport {
            matchIds = List.copyOf(Objects.requireNonNull(matchIds, "matchIds"));
            Objects.requireNonNull(ranAt, "ranAt");
        }
    }

    public ExpiryReport run() {
        Instant now = clock.instant();
        List<MatchReservation> due = reservations.findDueForExpiry(now);
        List<UUID> expiredIds = new ArrayList<>();

        for (MatchReservation reservation : due) {
            if (!"RESERVED".equals(reservation.state())) {
                continue;
            }
            MatchReservation expired = reservations.markExpired(reservation.id(), now);
            liveContexts.clearReservation(expired.accountAId(), expired.id());
            liveContexts.clearReservation(expired.accountBId(), expired.id());
            queueRestore.restoreEligibleAfterRelease(expired.accountAId(), REASON_LEASE_EXPIRED);
            queueRestore.restoreEligibleAfterRelease(expired.accountBId(), REASON_LEASE_EXPIRED);
            events.publishMatchReleased(
                    expired.id(),
                    expired.accountAId(),
                    expired.accountBId(),
                    REASON_LEASE_EXPIRED);
            expiredIds.add(expired.id());
        }

        return new ExpiryReport(expiredIds.size(), expiredIds, now);
    }
}
