package com.minduel.matchmaking.application;

import com.minduel.matchmaking.application.port.BattleCreationPort;
import com.minduel.matchmaking.application.port.LiveContextPort;
import com.minduel.matchmaking.application.port.MatchEventPublisher;
import com.minduel.matchmaking.application.port.MatchReservationStore;
import com.minduel.matchmaking.application.port.QueueRestorePort;
import com.minduel.matchmaking.domain.MatchReservation;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Records a single accept/decline on an active match lease (KB §11.6).
 *
 * <ul>
 *   <li>Both ACCEPT → create battle, mark ACCEPTED
 *   <li>Either DECLINE → release lease, clear live contexts, restore eligible participants, publish
 *       MATCH_RELEASED
 *   <li>Expired lease → EXPIRED without battle
 * </ul>
 */
@Service
public class RespondToMatchUseCase {
    private final MatchReservationStore reservations;
    private final BattleCreationPort battles;
    private final LiveContextPort liveContexts;
    private final QueueRestorePort queueRestore;
    private final MatchEventPublisher events;
    private final Clock clock;

    public RespondToMatchUseCase(
            MatchReservationStore reservations,
            BattleCreationPort battles,
            LiveContextPort liveContexts,
            QueueRestorePort queueRestore,
            MatchEventPublisher events,
            Clock clock) {
        this.reservations = Objects.requireNonNull(reservations, "reservations");
        this.battles = Objects.requireNonNull(battles, "battles");
        this.liveContexts = Objects.requireNonNull(liveContexts, "liveContexts");
        this.queueRestore = Objects.requireNonNull(queueRestore, "queueRestore");
        this.events = Objects.requireNonNull(events, "events");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public RespondToMatchResult respond(AcceptMatchCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Command and actor context are required");
        }
        if (actor.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        RespondToMatchResult result = respondToOwnedActiveLease(command, actor);
        if (result == null
                || !command.matchId().equals(result.matchId())
                || result.state() == null
                || result.leaseExpiresAt() == null) {
            throw new StateConflictException();
        }
        if ((result.state() == RespondToMatchResult.State.ACCEPTED) != (result.battleId() != null)) {
            throw new StateConflictException();
        }
        return result;
    }

    public RespondToMatchResult respondToOwnedActiveLease(
            AcceptMatchCommand command, ActorContext actor) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(actor, "actor");
        UUID accountId = actor.accountId().orElseThrow(AuthenticationFailureException::new);
        Instant now = clock.instant();

        MatchReservation reservation = reservations
                .findById(command.matchId())
                .orElseThrow(ObjectForbiddenException::new);

        if (!isParticipant(reservation, accountId)) {
            throw new ObjectForbiddenException();
        }

        OffsetDateTime leaseExpires =
                OffsetDateTime.ofInstant(reservation.expiresAt(), ZoneOffset.UTC);

        if ("ACCEPTED".equals(reservation.state())) {
            throw new StateConflictException();
        }
        if ("RELEASED".equals(reservation.state())) {
            return new RespondToMatchResult(
                    reservation.id(), RespondToMatchResult.State.DECLINED, leaseExpires, null);
        }
        if ("EXPIRED".equals(reservation.state())) {
            return new RespondToMatchResult(
                    reservation.id(), RespondToMatchResult.State.EXPIRED, leaseExpires, null);
        }
        if (!"RESERVED".equals(reservation.state())) {
            throw new StateConflictException();
        }

        if (!reservation.expiresAt().isAfter(now)) {
            reservations.markExpired(reservation.id(), now);
            releaseParticipants(reservation, "LEASE_EXPIRED");
            return new RespondToMatchResult(
                    reservation.id(), RespondToMatchResult.State.EXPIRED, leaseExpires, null);
        }

        if (command.expectedLeaseVersion() != reservation.leaseVersion()) {
            throw new StateConflictException();
        }

        if (decisionFor(reservation, accountId) != null) {
            return snapshotWhileReserved(reservation, leaseExpires);
        }

        String decision = command.decision().name();
        boolean recorded = reservations.recordDecision(
                reservation.id(),
                accountId,
                decision,
                command.expectedLeaseVersion(),
                now);
        if (!recorded) {
            MatchReservation latest =
                    reservations.findById(reservation.id()).orElseThrow(StateConflictException::new);
            return snapshotWhileReserved(latest, leaseExpires);
        }

        MatchReservation after =
                reservations.findById(reservation.id()).orElseThrow(StateConflictException::new);

        if ("DECLINE".equals(decision)) {
            reservations.markReleased(after.id(), now);
            releaseParticipants(after, "DECLINED");
            return new RespondToMatchResult(
                    after.id(), RespondToMatchResult.State.DECLINED, leaseExpires, null);
        }

        String peerDecision = otherDecision(after, accountId);
        if ("ACCEPT".equals(peerDecision)) {
            UUID battleId = battles.createBattleFromAcceptedMatch(after);
            reservations.markAccepted(after.id(), now);
            liveContexts.clearReservation(after.accountAId(), after.id());
            liveContexts.clearReservation(after.accountBId(), after.id());
            return new RespondToMatchResult(
                    after.id(), RespondToMatchResult.State.ACCEPTED, leaseExpires, battleId);
        }

        return new RespondToMatchResult(
                after.id(), RespondToMatchResult.State.PENDING, leaseExpires, null);
    }

    private void releaseParticipants(MatchReservation reservation, String reasonCode) {
        liveContexts.clearReservation(reservation.accountAId(), reservation.id());
        liveContexts.clearReservation(reservation.accountBId(), reservation.id());
        queueRestore.restoreEligibleAfterRelease(reservation.accountAId(), reasonCode);
        queueRestore.restoreEligibleAfterRelease(reservation.accountBId(), reasonCode);
        events.publishMatchReleased(
                reservation.id(), reservation.accountAId(), reservation.accountBId(), reasonCode);
    }

    private static boolean isParticipant(MatchReservation r, UUID accountId) {
        return r.accountAId().equals(accountId) || r.accountBId().equals(accountId);
    }

    private static String decisionFor(MatchReservation r, UUID accountId) {
        if (r.accountAId().equals(accountId)) {
            return r.accountADecision();
        }
        if (r.accountBId().equals(accountId)) {
            return r.accountBDecision();
        }
        return null;
    }

    private static String otherDecision(MatchReservation r, UUID accountId) {
        if (r.accountAId().equals(accountId)) {
            return r.accountBDecision();
        }
        return r.accountADecision();
    }

    private static RespondToMatchResult snapshotWhileReserved(
            MatchReservation reservation, OffsetDateTime leaseExpires) {
        String a = reservation.accountADecision();
        String b = reservation.accountBDecision();
        if ("DECLINE".equals(a) || "DECLINE".equals(b)) {
            return new RespondToMatchResult(
                    reservation.id(), RespondToMatchResult.State.DECLINED, leaseExpires, null);
        }
        return new RespondToMatchResult(
                reservation.id(), RespondToMatchResult.State.PENDING, leaseExpires, null);
    }
}
