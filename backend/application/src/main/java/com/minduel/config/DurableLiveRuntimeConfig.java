package com.minduel.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.battle.application.BattleTimeoutKind;
import com.minduel.battle.application.BattleTimerScheduler;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.BattleCommandIdempotencyPort;
import com.minduel.battle.application.port.BattleCommandPersistencePort;
import com.minduel.battle.application.port.BattleDeadlineStore;
import com.minduel.battle.application.port.BattleQuestionPreparationPort;
import com.minduel.battle.application.port.TimeoutCommandQueue;
import com.minduel.battle.domain.Battle;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleParticipant;
import com.minduel.common.outbox.OutboxEvent;
import com.minduel.common.outbox.OutboxRepository;
import com.minduel.matchmaking.application.PairCentroidCalculator;
import com.minduel.matchmaking.application.TenQuestionSetGenerator;
import com.minduel.matchmaking.application.port.BattleCreationPort;
import com.minduel.matchmaking.application.port.MatchEventPublisher;
import com.minduel.matchmaking.application.port.MatchReservationStore;
import com.minduel.matchmaking.application.port.QuestionCandidatePort;
import com.minduel.matchmaking.domain.MatchReservation;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Durable local runtime from match reservation through battle command/timer persistence. */
@Configuration(proxyBeanMethods = false)
class DurableLiveRuntimeConfig {
    private static final Duration ACCEPTANCE_LEASE = Duration.ofSeconds(20);

    @Bean
    MatchReservationStore matchReservationStore(
            JdbcTemplate jdbc, ObjectMapper mapper, ApplicationEventPublisher events) {
        return new JdbcMatchReservationStore(jdbc, mapper, events);
    }

    @Bean
    MatchEventPublisher matchEventPublisher(
            OutboxRepository outbox, StringRedisTemplate redis, ObjectMapper mapper, Clock clock) {
        return new MatchEventPublisher() {
            @Override
            public void publishMatchFound(UUID matchId, UUID a, UUID b, Instant expiresAt, long leaseVersion) {
                publish(
                        "MATCH_FOUND",
                        matchId,
                        a,
                        b,
                        Map.of(
                                "matchId", matchId.toString(),
                                "leaseExpiresAt", expiresAt.toString(),
                                "leaseVersion", leaseVersion));
            }

            @Override
            public void publishMatchReleased(UUID matchId, UUID a, UUID b, String reasonCode) {
                publish(
                        "MATCH_RELEASED",
                        matchId,
                        a,
                        b,
                        Map.of("matchId", matchId.toString(), "reason", safeReason(reasonCode)));
            }

            private void publish(String type, UUID matchId, UUID a, UUID b, Map<String, Object> payload) {
                Instant now = clock.instant();
                for (UUID recipient : List.of(a, b)) {
                    Map<String, Object> recipientPayload = new java.util.LinkedHashMap<>(payload);
                    recipientPayload.put("recipientAccountId", recipient.toString());
                    outbox.insert(OutboxEvent.create("match", matchId, type, 1, recipientPayload, now, now));
                    try {
                        redis.convertAndSend(
                                "participant-events:" + recipient,
                                mapper.writeValueAsString(Map.of(
                                        "schemaVersion",
                                        "1.0",
                                        "type",
                                        type,
                                        "recipientParticipantId",
                                        recipient.toString(),
                                        "serverTime",
                                        now.toString(),
                                        "payload",
                                        recipientPayload)));
                    } catch (Exception ex) {
                        throw new IllegalStateException("match event serialization failed", ex);
                    }
                }
            }
        };
    }

    @Bean
    BattleCreationPort battleCreationPort(
            JdbcTemplate jdbc, ObjectMapper mapper, Clock clock, PlatformTransactionManager transactions) {
        TransactionTemplate tx = new TransactionTemplate(transactions);
        return reservation -> tx.execute(status -> createBattle(jdbc, mapper, clock, reservation));
    }

    @Bean
    BattleQuestionPreparationPort battleQuestionPreparationPort(
            JdbcTemplate jdbc, QuestionCandidatePort candidates, TenQuestionSetGenerator generator) {
        return (battleId, competitionId, language, accountA, accountB) -> {
            Affinity affinityA = affinity(jdbc, accountA);
            Affinity affinityB = affinity(jdbc, accountB);
            PairCentroidCalculator.PairCentroid centroid = PairCentroidCalculator.compute(
                    affinityA.values(), affinityB.values(), affinityA.confidence(), affinityB.confidence());
            BigDecimal[] competitionVector = jdbc.queryForObject(
                    "SELECT values::text FROM minduel.competition_vector WHERE competition_version_id=?",
                    (rs, row) -> parseVector(rs.getString(1)),
                    competitionId);
            java.util.Set<String> boundariesA = boundaries(jdbc, accountA);
            java.util.Set<String> boundariesB = boundaries(jdbc, accountB);
            java.util.Set<UUID> recentlyExposed = java.util.Set.copyOf(jdbc.query(
                    "SELECT DISTINCT qv.question_id FROM minduel.question_exposure qe "
                            + "JOIN minduel.question_version qv ON qv.id=qe.question_version_id "
                            + "WHERE qe.account_id IN (?,?) AND qe.exposed_at>now()-interval '30 days'",
                    (rs, row) -> rs.getObject(1, UUID.class),
                    accountA,
                    accountB));
            return generator
                    .generate(new TenQuestionSetGenerator.GenerateCommand(
                            battleId,
                            competitionId,
                            language,
                            candidates.listForBattle(competitionId, language, accountA, accountB),
                            centroid,
                            competitionVector,
                            boundariesA,
                            boundariesB,
                            recentlyExposed,
                            TenQuestionSetGenerator.DEFAULT_TARGET_MEAN_DIFFICULTY))
                    .questionVersionIds();
        };
    }

    @Bean
    BattleAggregatePort battleAggregatePort(
            JdbcTemplate jdbc, ObjectMapper mapper, PlatformTransactionManager transactions) {
        TransactionTemplate tx = new TransactionTemplate(transactions);
        return new BattleAggregatePort() {
            @Override
            public Optional<BattleAggregate> findById(UUID battleId) {
                return readAggregate(jdbc, mapper, battleId);
            }

            @Override
            public void save(BattleAggregate aggregate) {
                tx.executeWithoutResult(status -> persistSnapshot(jdbc, mapper, aggregate));
            }
        };
    }

    @Bean
    BattleCommandIdempotencyPort battleCommandIdempotencyPort(JdbcTemplate jdbc) {
        return new BattleCommandIdempotencyPort() {
            @Override
            public Optional<String> findResult(UUID accountId, UUID commandId) {
                return jdbc.query(
                        "SELECT result_token FROM minduel.battle_command_idempotency "
                                + "WHERE principal_account_id=? AND client_command_id=?",
                        rs -> rs.next() ? Optional.of(rs.getString(1)) : Optional.empty(),
                        accountId,
                        commandId);
            }

            @Override
            public void putResult(UUID accountId, UUID commandId, String result) {
                jdbc.update(
                        "INSERT INTO minduel.battle_command_idempotency"
                                + "(principal_account_id,client_command_id,result_token) VALUES (?,?,?) "
                                + "ON CONFLICT (principal_account_id,client_command_id) DO NOTHING",
                        accountId,
                        commandId,
                        result);
            }
        };
    }

    @Bean
    BattleCommandPersistencePort battleCommandPersistencePort(
            JdbcTemplate jdbc, ObjectMapper mapper, OutboxRepository outbox, PlatformTransactionManager transactions) {
        TransactionTemplate tx = new TransactionTemplate(transactions);
        return new BattleCommandPersistencePort() {
            @Override
            public Optional<LoadedBattle> loadWithOptimisticLock(UUID battleId) {
                return readAggregate(jdbc, mapper, battleId).map(aggregate -> {
                    Battle snapshot = aggregate.toBattleSnapshot();
                    return new LoadedBattle(aggregate, snapshot, snapshot.version(), snapshot.sequence());
                });
            }

            @Override
            public CommitResult commit(CommitCommand command) {
                return tx.execute(status -> {
                    Battle before = command.beforeSnapshot();
                    Battle after = command.afterAggregate().toBattleSnapshot();
                    int updated = jdbc.update(
                            "UPDATE minduel.battle SET state=?,current_round=?,sequence=?,version=version+1,"
                                    + "competition_version_id=?,started_at=?,completed_at=?,termination_reason=? "
                                    + "WHERE id=? AND version=? AND sequence=? AND state=?",
                            after.state(),
                            after.currentRound(),
                            after.sequence(),
                            after.competitionVersionId(),
                            sqlTime(after.startedAt()),
                            sqlTime(after.completedAt()),
                            after.terminationReason(),
                            after.id(),
                            before.version(),
                            before.sequence(),
                            before.state());
                    if (updated != 1) {
                        status.setRollbackOnly();
                        return new CommitResult(false, 0, 0);
                    }
                    command.afterAggregate().alignDurableVersion(before.version() + 1);
                    persistSnapshot(jdbc, mapper, command.afterAggregate());
                    command.stateEvents()
                            .forEach(event -> jdbc.update(
                                    "INSERT INTO minduel.battle_state_event"
                                            + "(id,battle_id,sequence,event_type,payload_json,occurred_at,correlation_id) "
                                            + "VALUES (?,?,?,?,?::jsonb,?,?) ON CONFLICT (battle_id,sequence) DO NOTHING",
                                    event.id(),
                                    event.battleId(),
                                    event.sequence(),
                                    event.eventType(),
                                    event.payloadJson(),
                                    sqlTime(event.occurredAt()),
                                    event.correlationId()));
                    command.outboxEvents().forEach(outbox::insert);
                    return new CommitResult(
                            true,
                            command.stateEvents().size(),
                            command.outboxEvents().size());
                });
            }
        };
    }

    @Bean
    BattleDeadlineStore battleDeadlineStore(JdbcTemplate jdbc) {
        return new BattleDeadlineStore() {
            @Override
            public void upsert(DeadlineRecord d) {
                jdbc.update(
                        "INSERT INTO minduel.battle_deadline"
                                + "(id,battle_id,timeout_kind,round_number,fire_at,idempotency_key,cancelled,created_at) "
                                + "VALUES (?,?,?,?,?,?,?,?) ON CONFLICT (idempotency_key) DO UPDATE SET "
                                + "fire_at=excluded.fire_at,cancelled=excluded.cancelled,enqueued_at=NULL",
                        d.id(),
                        d.battleId(),
                        d.kind().name(),
                        d.roundNumber(),
                        sqlTime(d.fireAt()),
                        d.idempotencyKey(),
                        d.cancelled(),
                        sqlTime(d.createdAt()));
            }

            @Override
            public Optional<DeadlineRecord> findByIdempotencyKey(String key) {
                return jdbc.query(
                        "SELECT * FROM minduel.battle_deadline WHERE idempotency_key=?",
                        rs -> rs.next() ? Optional.of(deadline(rs)) : Optional.empty(),
                        key);
            }

            @Override
            public List<DeadlineRecord> findDue(Instant now, int limit) {
                return jdbc.query(
                        "SELECT * FROM minduel.battle_deadline WHERE NOT cancelled AND enqueued_at IS NULL "
                                + "AND fire_at<=? ORDER BY fire_at LIMIT ? FOR UPDATE SKIP LOCKED",
                        (rs, row) -> deadline(rs),
                        sqlTime(now),
                        limit);
            }

            @Override
            public void cancel(UUID battleId, BattleTimeoutKind kind, int round) {
                jdbc.update(
                        "UPDATE minduel.battle_deadline SET cancelled=true WHERE battle_id=? "
                                + "AND timeout_kind=? AND round_number=?",
                        battleId,
                        kind.name(),
                        round);
            }

            @Override
            public void markEnqueued(UUID id) {
                jdbc.update(
                        "UPDATE minduel.battle_deadline SET enqueued_at=now() WHERE id=? AND enqueued_at IS NULL", id);
            }
        };
    }

    @Bean
    TimeoutCommandQueue timeoutCommandQueue(JdbcTemplate jdbc) {
        return command -> jdbc.update(
                        "INSERT INTO minduel.battle_timeout_command"
                                + "(command_id,battle_id,timeout_kind,round_number,idempotency_key,due_at,enqueued_at) "
                                + "VALUES (?,?,?,?,?,?,?) ON CONFLICT (idempotency_key) DO NOTHING",
                        command.commandId(),
                        command.battleId(),
                        command.kind().name(),
                        command.roundNumber(),
                        command.idempotencyKey(),
                        sqlTime(command.dueAt()),
                        sqlTime(command.enqueuedAt()))
                == 1;
    }

    @Bean
    MatchReservationExpiryJob matchReservationExpiryJob(
            MatchReservationStore reservations,
            MatchEventPublisher events,
            com.minduel.matchmaking.application.port.QueueRestorePort restore,
            com.minduel.matchmaking.application.port.LiveContextPort contexts,
            Clock clock,
            DistributedJobLease leases,
            TaskScheduler taskScheduler) {
        return new MatchReservationExpiryJob(reservations, events, restore, contexts, clock, leases, taskScheduler);
    }

    @Bean
    BattleDeadlineScannerJob battleDeadlineScannerJob(
            BattleTimerScheduler scheduler, DistributedJobLease leases, TaskScheduler taskScheduler) {
        return new BattleDeadlineScannerJob(scheduler, leases, taskScheduler);
    }

    static final class BattleDeadlineScannerJob {
        private final BattleTimerScheduler scheduler;
        private final DistributedJobLease leases;
        private final TaskScheduler taskScheduler;

        BattleDeadlineScannerJob(
                BattleTimerScheduler scheduler, DistributedJobLease leases, TaskScheduler taskScheduler) {
            this.scheduler = scheduler;
            this.leases = leases;
            this.taskScheduler = taskScheduler;
        }

        @Scheduled(fixedDelayString = "${minduel.battle.deadline-scan-delay-ms:5000}")
        public void enqueueDue() {
            leases.run("battle-timers", scheduler::scanAndEnqueueDue);
        }

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
        public void scheduleNearestDeadline(BattleTimerScheduler.DeadlineScheduled event) {
            taskScheduler.schedule(this::enqueueDue, event.fireAt());
        }
    }

    static final class MatchReservationExpiryJob {
        private final MatchReservationStore reservations;
        private final MatchEventPublisher events;
        private final com.minduel.matchmaking.application.port.QueueRestorePort restore;
        private final com.minduel.matchmaking.application.port.LiveContextPort contexts;
        private final Clock clock;
        private final DistributedJobLease leases;
        private final TaskScheduler taskScheduler;

        MatchReservationExpiryJob(
                MatchReservationStore reservations,
                MatchEventPublisher events,
                com.minduel.matchmaking.application.port.QueueRestorePort restore,
                com.minduel.matchmaking.application.port.LiveContextPort contexts,
                Clock clock,
                DistributedJobLease leases,
                TaskScheduler taskScheduler) {
            this.reservations = reservations;
            this.events = events;
            this.restore = restore;
            this.contexts = contexts;
            this.clock = clock;
            this.leases = leases;
            this.taskScheduler = taskScheduler;
        }

        @Scheduled(fixedDelayString = "${minduel.matchmaking.reservation-expiry-delay-ms:5000}")
        public void expireDue() {
            leases.run("match-reservation-expiry", this::expireDueLeases);
        }

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
        public void scheduleNearestExpiry(ReservationExpiryScheduled event) {
            taskScheduler.schedule(this::expireDue, event.expiresAt());
        }

        private void expireDueLeases() {
            for (MatchReservation reservation : reservations.findDueForExpiry(clock.instant())) {
                reservations.markExpired(reservation.id(), clock.instant());
                contexts.clearReservation(reservation.accountAId(), reservation.id());
                contexts.clearReservation(reservation.accountBId(), reservation.id());
                restore.restoreEligibleAfterRelease(reservation.accountAId(), "LEASE_EXPIRED");
                restore.restoreEligibleAfterRelease(reservation.accountBId(), "LEASE_EXPIRED");
                events.publishMatchReleased(
                        reservation.id(), reservation.accountAId(), reservation.accountBId(), "EXPIRED");
            }
        }
    }

    private static UUID createBattle(JdbcTemplate jdbc, ObjectMapper mapper, Clock clock, MatchReservation r) {
        List<UUID> existing = jdbc.query(
                "SELECT id FROM minduel.battle WHERE match_reservation_id=?",
                (rs, row) -> rs.getObject(1, UUID.class),
                r.id());
        if (!existing.isEmpty()) return existing.getFirst();
        for (UUID accountId : java.util.stream.Stream.of(r.accountAId(), r.accountBId()).sorted().toList()) {
            jdbc.queryForObject("SELECT id FROM minduel.account WHERE id=? FOR UPDATE", UUID.class, accountId);
            if (!Boolean.TRUE.equals(jdbc.queryForObject("SELECT minduel.assessment_game_ready(?)", Boolean.class, accountId))) {
                throw new com.minduel.matchmaking.application.QueueDeniedException(
                        com.minduel.matchmaking.domain.QueueEligibility.denied(
                                com.minduel.matchmaking.domain.QueueEligibility.DenialReason.ASSESSMENT_REQUIRED));
            }
        }
        Profile a = profile(jdbc, r.accountAId());
        Profile b = profile(jdbc, r.accountBId());
        UUID battleId = UUID.randomUUID();
        BattleAggregate aggregate = BattleAggregate.createFromAcceptedMatch(
                battleId,
                r.id(),
                r.language(),
                r.competitionVersionId(),
                r.accountAId(),
                a.alias(),
                a.avatar(),
                r.accountBId(),
                b.alias(),
                b.avatar(),
                "battle-v1",
                "score-v1",
                "progression-v1",
                clock.instant(),
                UUID.randomUUID());
        Battle snapshot = aggregate.toBattleSnapshot();
        List<UUID> inserted = jdbc.query(
                "INSERT INTO minduel.battle(id,match_reservation_id,language,competition_version_id,state,"
                        + "current_round,sequence,version,battle_rule_version,scoring_rule_version,progression_rule_version,"
                        + "created_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?) "
                        + "ON CONFLICT (match_reservation_id) DO NOTHING RETURNING id",
                (rs, row) -> rs.getObject(1, UUID.class),
                snapshot.id(),
                snapshot.matchReservationId(),
                snapshot.language(),
                snapshot.competitionVersionId(),
                snapshot.state(),
                snapshot.currentRound(),
                snapshot.sequence(),
                snapshot.version(),
                snapshot.battleRuleVersion(),
                snapshot.scoringRuleVersion(),
                snapshot.progressionRuleVersion(),
                sqlTime(snapshot.createdAt()));
        if (inserted.isEmpty()) {
            return jdbc.queryForObject(
                    "SELECT id FROM minduel.battle WHERE match_reservation_id=?", UUID.class, r.id());
        }
        for (BattleParticipant p : aggregate.participants()) {
            jdbc.update(
                    "INSERT INTO minduel.battle_participant(id,battle_id,account_id,seat,"
                            + "public_alias_snapshot,avatar_snapshot,connected,joined_at) VALUES (?,?,?,?,?,?,?,?)",
                    p.id(),
                    p.battleId(),
                    p.accountId(),
                    p.seat(),
                    p.publicAliasSnapshot(),
                    p.avatarSnapshot(),
                    p.connected(),
                    sqlTime(p.joinedAt()));
        }
        persistSnapshot(jdbc, mapper, aggregate);
        return battleId;
    }

    private static Profile profile(JdbcTemplate jdbc, UUID accountId) {
        return jdbc.queryForObject(
                "SELECT alias,avatar_id FROM minduel.participant_profile WHERE account_id=?",
                (rs, row) -> new Profile(rs.getString(1), rs.getObject(2, UUID.class)),
                accountId);
    }

    private static Affinity affinity(JdbcTemplate jdbc, UUID accountId) {
        return jdbc.query(
                "SELECT values::text,confidence_values FROM minduel.affinity_vector "
                        + "WHERE account_id=? AND superseded_at IS NULL AND matching_enabled "
                        + "ORDER BY created_at DESC LIMIT 1",
                rs -> {
                    if (!rs.next()) {
                        return Affinity.empty();
                    }
                    Object[] confidenceValues = (Object[]) rs.getArray(2).getArray();
                    BigDecimal[] confidence = new BigDecimal[confidenceValues.length];
                    for (int index = 0; index < confidenceValues.length; index++) {
                        confidence[index] = new BigDecimal(confidenceValues[index].toString());
                    }
                    return new Affinity(parseVector(rs.getString(1)), confidence);
                },
                accountId);
    }

    private static java.util.Set<String> boundaries(JdbcTemplate jdbc, UUID accountId) {
        return java.util.Set.copyOf(jdbc.query(
                "SELECT boundary_code FROM minduel.content_boundary WHERE account_id=?",
                (rs, row) -> rs.getString(1),
                accountId));
    }

    private static BigDecimal[] parseVector(String raw) {
        String[] parts = raw.substring(1, raw.length() - 1).split(",");
        BigDecimal[] vector = new BigDecimal[parts.length];
        for (int index = 0; index < parts.length; index++) {
            vector[index] = new BigDecimal(parts[index].strip());
        }
        return vector;
    }

    private static Timestamp sqlTime(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static Optional<BattleAggregate> readAggregate(JdbcTemplate jdbc, ObjectMapper mapper, UUID battleId) {
        return jdbc.query(
                "SELECT state_json FROM minduel.battle_aggregate_snapshot WHERE battle_id=?",
                rs -> {
                    if (!rs.next()) return Optional.empty();
                    try {
                        return Optional.of(BattleAggregate.rehydrate(
                                mapper.readValue(rs.getString(1), BattleAggregate.PersistedState.class)));
                    } catch (Exception ex) {
                        throw new IllegalStateException("invalid durable battle snapshot", ex);
                    }
                },
                battleId);
    }

    private static void persistSnapshot(JdbcTemplate jdbc, ObjectMapper mapper, BattleAggregate aggregate) {
        try {
            String stateJson = mapper.writeValueAsString(aggregate.persistedState());
            int updated = jdbc.update(
                    "INSERT INTO minduel.battle_aggregate_snapshot(battle_id,state_json,optimistic_version) "
                            + "VALUES (?,?::jsonb,?) ON CONFLICT (battle_id) DO UPDATE SET "
                            + "state_json=excluded.state_json,optimistic_version=excluded.optimistic_version,updated_at=now() "
                            + "WHERE minduel.battle_aggregate_snapshot.optimistic_version < excluded.optimistic_version",
                    aggregate.battleId(),
                    stateJson,
                    aggregate.version());
            if (updated == 0) {
                boolean sameState = Boolean.TRUE.equals(jdbc.queryForObject(
                        "SELECT optimistic_version=? AND state_json=?::jsonb "
                                + "FROM minduel.battle_aggregate_snapshot WHERE battle_id=?",
                        Boolean.class,
                        aggregate.version(),
                        stateJson,
                        aggregate.battleId()));
                if (!sameState) {
                    throw new IllegalStateException("battle aggregate optimistic version conflict");
                }
            }
        } catch (Exception ex) {
            if (ex instanceof IllegalStateException stateConflict) {
                throw stateConflict;
            }
            throw new IllegalStateException("battle snapshot persistence failed", ex);
        }
    }

    private static BattleDeadlineStore.DeadlineRecord deadline(ResultSet rs) throws SQLException {
        return new BattleDeadlineStore.DeadlineRecord(
                rs.getObject("id", UUID.class),
                rs.getObject("battle_id", UUID.class),
                BattleTimeoutKind.valueOf(rs.getString("timeout_kind")),
                rs.getInt("round_number"),
                rs.getTimestamp("fire_at").toInstant(),
                rs.getString("idempotency_key"),
                rs.getBoolean("cancelled"),
                rs.getTimestamp("created_at").toInstant());
    }

    private static String safeReason(String raw) {
        return raw == null
                ? "INVALIDATED"
                : switch (raw) {
                    case "DECLINED" -> "DECLINED";
                    case "EXPIRED", "LEASE_EXPIRED" -> "EXPIRED";
                    default -> "INVALIDATED";
                };
    }

    private record Profile(String alias, UUID avatar) {}

    record ReservationExpiryScheduled(Instant expiresAt) {}

    private record Affinity(BigDecimal[] values, BigDecimal[] confidence) {
        private static Affinity empty() {
            BigDecimal[] values = new BigDecimal[PairCentroidCalculator.DIMENSION_COUNT];
            BigDecimal[] confidence = new BigDecimal[PairCentroidCalculator.DIMENSION_COUNT];
            java.util.Arrays.fill(values, BigDecimal.ZERO);
            java.util.Arrays.fill(confidence, BigDecimal.ZERO);
            return new Affinity(values, confidence);
        }
    }

    private static final class JdbcMatchReservationStore implements MatchReservationStore {
        private final JdbcTemplate jdbc;
        private final ObjectMapper mapper;
        private final ApplicationEventPublisher events;

        JdbcMatchReservationStore(JdbcTemplate jdbc, ObjectMapper mapper, ApplicationEventPublisher events) {
            this.jdbc = jdbc;
            this.mapper = mapper;
            this.events = events;
        }

        @Override
        public MatchReservation save(MatchReservation r) {
            if (!Duration.between(r.reservedAt(), r.expiresAt()).equals(ACCEPTANCE_LEASE)) {
                throw new IllegalArgumentException("match acceptance lease must be exactly 20 seconds");
            }
            try {
                jdbc.update(
                        "INSERT INTO minduel.match_reservation(id,account_a_id,account_b_id,mode,language,"
                                + "competition_version_id,algorithm_version,score_components,lease_version,reserved_at,"
                                + "expires_at,state,account_a_decision,account_b_decision) VALUES (?,?,?,?,?,?,?,?::jsonb,?,?,?,?,?,?)",
                        r.id(),
                        r.accountAId(),
                        r.accountBId(),
                        r.mode(),
                        r.language(),
                        r.competitionVersionId(),
                        r.algorithmVersion(),
                        mapper.writeValueAsString(r.scoreComponents()),
                        r.leaseVersion(),
                        sqlTime(r.reservedAt()),
                        sqlTime(r.expiresAt()),
                        r.state(),
                        r.accountADecision(),
                        r.accountBDecision());
                events.publishEvent(new ReservationExpiryScheduled(r.expiresAt()));
                return r;
            } catch (Exception ex) {
                throw new IllegalStateException("reservation persistence failed", ex);
            }
        }

        @Override
        public Optional<MatchReservation> findById(UUID id) {
            return find("WHERE id=?", id);
        }

        @Override
        public Optional<MatchReservation> findActiveForAccount(UUID id, Instant now) {
            return find(
                    "WHERE (account_a_id=? OR account_b_id=?) AND state='RESERVED' AND expires_at>? "
                            + "ORDER BY expires_at DESC LIMIT 1",
                    id,
                    id,
                    sqlTime(now));
        }

        @Override
        public boolean recordDecision(UUID match, UUID account, String decision, long version, Instant at) {
            return jdbc.update(
                            "UPDATE minduel.match_reservation SET "
                                    + "account_a_decision=CASE WHEN account_a_id=? THEN ? ELSE account_a_decision END,"
                                    + "account_b_decision=CASE WHEN account_b_id=? THEN ? ELSE account_b_decision END "
                                    + "WHERE id=? AND state='RESERVED' AND expires_at>? AND lease_version=? AND "
                                    + "((account_a_id=? AND account_a_decision IS NULL) OR "
                                    + "(account_b_id=? AND account_b_decision IS NULL))",
                            account,
                            decision,
                            account,
                            decision,
                            match,
                            sqlTime(at),
                            version,
                            account,
                            account)
                    == 1;
        }

        @Override
        public MatchReservation markAccepted(UUID id, Instant at) {
            return transition(id, "ACCEPTED");
        }

        @Override
        public MatchReservation markReleased(UUID id, Instant at) {
            return transition(id, "RELEASED");
        }

        @Override
        public MatchReservation markExpired(UUID id, Instant at) {
            return transition(id, "EXPIRED");
        }

        @Override
        public List<MatchReservation> findDueForExpiry(Instant now) {
            return jdbc.query(
                    "SELECT * FROM minduel.match_reservation WHERE state='RESERVED' AND expires_at<=? "
                            + "ORDER BY expires_at LIMIT 100 FOR UPDATE SKIP LOCKED",
                    (rs, row) -> map(rs),
                    sqlTime(now));
        }

        private MatchReservation transition(UUID id, String state) {
            jdbc.update(
                    "UPDATE minduel.match_reservation SET state=?,lease_version=lease_version+1 "
                            + "WHERE id=? AND state='RESERVED'",
                    state,
                    id);
            return findById(id).orElseThrow();
        }

        private Optional<MatchReservation> find(String where, Object... args) {
            return jdbc.query(
                    "SELECT * FROM minduel.match_reservation " + where,
                    rs -> rs.next() ? Optional.of(map(rs)) : Optional.empty(),
                    args);
        }

        private MatchReservation map(ResultSet rs) throws SQLException {
            try {
                Map<String, Object> components =
                        mapper.readValue(rs.getString("score_components"), new TypeReference<>() {});
                return new MatchReservation(
                        rs.getObject("id", UUID.class),
                        rs.getObject("account_a_id", UUID.class),
                        rs.getObject("account_b_id", UUID.class),
                        rs.getString("mode"),
                        rs.getString("language").strip(),
                        rs.getObject("competition_version_id", UUID.class),
                        rs.getString("algorithm_version"),
                        components,
                        rs.getLong("lease_version"),
                        rs.getTimestamp("reserved_at").toInstant(),
                        rs.getTimestamp("expires_at").toInstant(),
                        rs.getString("state"),
                        rs.getString("account_a_decision"),
                        rs.getString("account_b_decision"));
            } catch (Exception ex) {
                throw new SQLException("invalid reservation JSON", ex);
            }
        }
    }
}
