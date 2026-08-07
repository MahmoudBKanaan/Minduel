package com.minduel.matchmaking.application;

import com.minduel.common.redis.RedisKeys;
import com.minduel.matchmaking.application.port.AtomicMatchReservationPort;
import com.minduel.matchmaking.application.port.AtomicReservationCommand;
import com.minduel.matchmaking.application.port.AtomicReservationResult;
import com.minduel.matchmaking.application.port.AtomicReservationResultCode;
import com.minduel.matchmaking.application.port.MatchEventPublisher;
import com.minduel.matchmaking.application.port.MatchReservationStore;
import com.minduel.matchmaking.domain.MatchReservation;
import com.minduel.matchmaking.domain.QueuePartition;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Atomically reserves a two-user match (KB §11.6).
 *
 * <ol>
 *   <li>Revalidate via Redis atomic script (queue membership, partition, live context, eligibility)
 *   <li>Create durable match reservation with a 20-second acceptance lease
 *   <li>Publish {@code MATCH_FOUND} to both participants
 * </ol>
 */
@Service
public class ReserveMatchUseCase {
    /** Acceptance window (KB §11.6). */
    public static final Duration ACCEPTANCE_LEASE = Duration.ofSeconds(20);
    /** Redis reservation TTL includes small cleanup margin (KB RedisKeys). */
    public static final Duration REDIS_RESERVATION_TTL = RedisKeys.RESERVATION_TTL;

    public static final Duration LIVE_CONTEXT_TTL = Duration.ofSeconds(30);
    public static final String INITIAL_LEASE_VERSION = "0";
    public static final String INITIAL_DECISIONS = "PENDING,PENDING";

    private final AtomicMatchReservationPort atomicReservation;
    private final MatchReservationStore reservations;
    private final MatchEventPublisher events;
    private final Clock clock;

    public ReserveMatchUseCase(
            AtomicMatchReservationPort atomicReservation,
            MatchReservationStore reservations,
            MatchEventPublisher events,
            Clock clock) {
        this.atomicReservation = Objects.requireNonNull(atomicReservation, "atomicReservation");
        this.reservations = Objects.requireNonNull(reservations, "reservations");
        this.events = Objects.requireNonNull(events, "events");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record ReserveMatchCommand(
            UUID accountAId,
            UUID accountBId,
            QueuePartition partition,
            String algorithmVersion,
            Map<String, Object> scoreComponents,
            String expectedLiveContextA,
            String expectedLiveContextB,
            String expectedEligibilityToken,
            UUID membershipIdA,
            UUID membershipIdB) {
        public ReserveMatchCommand {
            Objects.requireNonNull(accountAId, "accountAId");
            Objects.requireNonNull(accountBId, "accountBId");
            if (accountAId.equals(accountBId)) {
                throw new IllegalArgumentException("accounts must differ");
            }
            Objects.requireNonNull(partition, "partition");
            algorithmVersion =
                    Objects.requireNonNull(algorithmVersion, "algorithmVersion").strip();
            if (algorithmVersion.isEmpty() || algorithmVersion.length() > 40) {
                throw new IllegalArgumentException("algorithmVersion invalid");
            }
            scoreComponents = Map.copyOf(Objects.requireNonNull(scoreComponents, "scoreComponents"));
            Objects.requireNonNull(expectedLiveContextA, "expectedLiveContextA");
            Objects.requireNonNull(expectedLiveContextB, "expectedLiveContextB");
            Objects.requireNonNull(expectedEligibilityToken, "expectedEligibilityToken");
            Objects.requireNonNull(membershipIdA, "membershipIdA");
            Objects.requireNonNull(membershipIdB, "membershipIdB");
        }
    }

    public record ReserveMatchResult(
            UUID matchId,
            long leaseVersion,
            OffsetDateTime reservedAt,
            OffsetDateTime leaseExpiresAt,
            String partitionKey) {}

    public ReserveMatchResult reserve(ReserveMatchCommand command) {
        Objects.requireNonNull(command, "command");
        Instant now = clock.instant();
        Instant expiresAt = now.plus(ACCEPTANCE_LEASE);

        OrderedPair pair = order(command.accountAId(), command.accountBId());
        UUID matchId = UUID.randomUUID();

        String expectedLiveA =
                pair.a().equals(command.accountAId()) ? command.expectedLiveContextA() : command.expectedLiveContextB();
        String expectedLiveB =
                pair.a().equals(command.accountAId()) ? command.expectedLiveContextB() : command.expectedLiveContextA();

        AtomicReservationCommand redisCommand = new AtomicReservationCommand(
                command.partition().key(),
                RedisKeys.queueMember(pair.a()),
                RedisKeys.queueMember(pair.b()),
                RedisKeys.accountLiveContext(pair.a()),
                RedisKeys.accountLiveContext(pair.b()),
                RedisKeys.reservation(matchId),
                "eligibility:" + matchId,
                pair.a(),
                pair.b(),
                command.partition().key(),
                expectedLiveA,
                expectedLiveB,
                command.expectedEligibilityToken(),
                matchId,
                INITIAL_LEASE_VERSION,
                expiresAt.toEpochMilli(),
                REDIS_RESERVATION_TTL,
                LIVE_CONTEXT_TTL,
                INITIAL_DECISIONS);

        AtomicReservationResult atomic = atomicReservation.reserve(redisCommand);
        if (!atomic.isSuccess()) {
            throw mapAtomicFailure(atomic.code());
        }

        Map<String, Object> components = new LinkedHashMap<>(command.scoreComponents());
        components.put("membershipIdA", command.membershipIdA().toString());
        components.put("membershipIdB", command.membershipIdB().toString());
        components.put("partitionKey", command.partition().key());

        MatchReservation durable = new MatchReservation(
                matchId,
                pair.a(),
                pair.b(),
                command.partition().mode().name(),
                command.partition().language(),
                command.partition().competitionVersionId(),
                command.algorithmVersion(),
                components,
                0L,
                now,
                expiresAt,
                "RESERVED",
                null,
                null);
        reservations.save(durable);

        events.publishMatchFound(matchId, pair.a(), pair.b(), expiresAt, 0L);

        return new ReserveMatchResult(
                matchId,
                0L,
                OffsetDateTime.ofInstant(now, ZoneOffset.UTC),
                OffsetDateTime.ofInstant(expiresAt, ZoneOffset.UTC),
                command.partition().key());
    }

    private static RuntimeException mapAtomicFailure(AtomicReservationResultCode code) {
        return switch (code) {
            case NOT_IN_QUEUE, PARTITION_MISMATCH, LIVE_CONTEXT_MISMATCH, ELIGIBILITY_FAILED ->
                new StateConflictException();
            case RESERVATION_EXISTS -> new StateConflictException();
            case INVALID_ARGS -> new IllegalArgumentException("reservation arguments invalid");
            case UNKNOWN, OK -> new StateConflictException();
        };
    }

    /** Canonically ordered pair (string UUID order) for durable storage. */
    public static OrderedPair order(UUID accountX, UUID accountY) {
        if (accountX.toString().compareTo(accountY.toString()) < 0) {
            return new OrderedPair(accountX, accountY);
        }
        return new OrderedPair(accountY, accountX);
    }

    public record OrderedPair(UUID a, UUID b) {}
}
