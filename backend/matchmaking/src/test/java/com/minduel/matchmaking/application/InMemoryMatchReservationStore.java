package com.minduel.matchmaking.application;

import com.minduel.matchmaking.application.port.MatchReservationStore;
import com.minduel.matchmaking.domain.MatchReservation;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory durable reservation store for unit tests. */
public final class InMemoryMatchReservationStore implements MatchReservationStore {
    private final Map<UUID, MatchReservation> byId = new ConcurrentHashMap<>();

    @Override
    public MatchReservation save(MatchReservation reservation) {
        byId.put(reservation.id(), reservation);
        return reservation;
    }

    @Override
    public Optional<MatchReservation> findById(UUID id) {
        return Optional.ofNullable(byId.get(id));
    }

    @Override
    public Optional<MatchReservation> findActiveForAccount(UUID accountId, Instant now) {
        return byId.values().stream()
                .filter(r -> "RESERVED".equals(r.state()))
                .filter(r -> r.expiresAt().isAfter(now))
                .filter(r -> r.accountAId().equals(accountId) || r.accountBId().equals(accountId))
                .findFirst();
    }

    @Override
    public boolean recordDecision(
            UUID matchId, UUID accountId, String decision, long expectedLeaseVersion, Instant decidedAt) {
        MatchReservation current = byId.get(matchId);
        if (current == null || !"RESERVED".equals(current.state())) {
            return false;
        }
        if (current.leaseVersion() != expectedLeaseVersion) {
            return false;
        }
        String aDecision = current.accountADecision();
        String bDecision = current.accountBDecision();
        if (current.accountAId().equals(accountId)) {
            if (aDecision != null) {
                return false;
            }
            aDecision = decision;
        } else if (current.accountBId().equals(accountId)) {
            if (bDecision != null) {
                return false;
            }
            bDecision = decision;
        } else {
            return false;
        }
        byId.put(
                matchId,
                new MatchReservation(
                        current.id(),
                        current.accountAId(),
                        current.accountBId(),
                        current.mode(),
                        current.language(),
                        current.competitionVersionId(),
                        current.algorithmVersion(),
                        current.scoreComponents(),
                        current.leaseVersion(),
                        current.reservedAt(),
                        current.expiresAt(),
                        current.state(),
                        aDecision,
                        bDecision));
        return true;
    }

    @Override
    public MatchReservation markAccepted(UUID matchId, Instant at) {
        return replaceState(matchId, "ACCEPTED");
    }

    @Override
    public MatchReservation markReleased(UUID matchId, Instant at) {
        return replaceState(matchId, "RELEASED");
    }

    @Override
    public MatchReservation markExpired(UUID matchId, Instant at) {
        return replaceState(matchId, "EXPIRED");
    }

    @Override
    public List<MatchReservation> findDueForExpiry(Instant now) {
        List<MatchReservation> due = new ArrayList<>();
        for (MatchReservation r : byId.values()) {
            if ("RESERVED".equals(r.state()) && !r.expiresAt().isAfter(now)) {
                due.add(r);
            }
        }
        return List.copyOf(due);
    }

    private MatchReservation replaceState(UUID matchId, String state) {
        MatchReservation current = byId.get(matchId);
        if (current == null) {
            throw new IllegalStateException("missing reservation");
        }
        MatchReservation updated = new MatchReservation(
                current.id(),
                current.accountAId(),
                current.accountBId(),
                current.mode(),
                current.language(),
                current.competitionVersionId(),
                current.algorithmVersion(),
                current.scoreComponents(),
                current.leaseVersion(),
                current.reservedAt(),
                current.expiresAt(),
                state,
                current.accountADecision(),
                current.accountBDecision());
        byId.put(matchId, updated);
        return updated;
    }
}
