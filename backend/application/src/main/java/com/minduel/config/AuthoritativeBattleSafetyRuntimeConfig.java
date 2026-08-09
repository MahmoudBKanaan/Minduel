package com.minduel.config;

import com.minduel.battle.application.BattleSnapshotResult;
import com.minduel.battle.application.GetBattleSnapshotUseCase;
import com.minduel.battle.application.GetHistoryUseCase;
import com.minduel.battle.application.HistoryResult;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.CompetitionOptionsPort;
import com.minduel.battle.application.port.ProgressionAwardPort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleParticipant;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.RoundState;
import com.minduel.common.outbox.OutboxEvent;
import com.minduel.common.outbox.OutboxRepository;
import com.minduel.progression.application.AwardExperienceUseCase;
import com.minduel.progression.application.ExperienceCalculator.OutcomeClass;
import com.minduel.safety.application.ModeratorAuthorityPort;
import com.minduel.safety.application.ReportContextPort;
import com.minduel.safety.application.SafetyOperationalAlertPort;
import com.minduel.safety.application.SensitiveNoteCipher;
import com.minduel.safety.domain.ModerationAction;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

/** Authoritative local adapters for battle negotiation, progression and safety operations. */
@Configuration(proxyBeanMethods = false)
class AuthoritativeBattleSafetyRuntimeConfig {

    @Bean
    GetBattleSnapshotUseCase getBattleSnapshotUseCase(BattleAggregatePort aggregates, JdbcTemplate jdbc) {
        return (query, actor) -> {
            UUID accountId = actor.accountId().orElseThrow();
            BattleAggregate aggregate = aggregates.findById(query.battleId()).orElseThrow();
            BattleParticipant own = participant(aggregate, accountId);
            BattleParticipant opponent = aggregate.participants().stream()
                    .filter(p -> !p.accountId().equals(accountId))
                    .findFirst()
                    .orElseThrow();
            BattleSnapshotResult.State state = snapshotState(aggregate);
            OffsetDateTime deadline = deadline(aggregate, jdbc);
            BattleAggregate.RoundRuntimeState round = aggregate.persistedState().currentRound();
            boolean submitted = round != null
                    && (round.lockedScores().containsKey(accountId)
                            || round.fairnessRespondents().contains(accountId)
                            || round.readiness().contains(accountId));
            return new BattleSnapshotResult(
                    aggregate.battleId(),
                    state,
                    aggregate.sequence(),
                    deadline,
                    new BattleSnapshotResult.ParticipantState(
                            own.id(),
                            aggregate.isControlReady(accountId) && aggregate.isMediaReady(accountId),
                            own.connected(),
                            submitted),
                    new BattleSnapshotResult.SafeOpponent(
                            opponent.id(),
                            opponent.publicAliasSnapshot(),
                            opponent.avatarSnapshot().toString(),
                            aggregate.isControlReady(opponent.accountId())
                                    && aggregate.isMediaReady(opponent.accountId()),
                            opponent.connected()));
        };
    }

    @Bean
    GetHistoryUseCase getHistoryUseCase(JdbcTemplate jdbc) {
        return (query, actor) -> {
            UUID accountId = actor.accountId().orElseThrow();
            HistoryCursor before = HistoryCursor.parse(query.cursor());
            List<HistoryResult.HistoryBattle> rows = jdbc.query(
                    "SELECT b.id,b.competition_version_id,cl.title,COALESCE(br.finalised_at,b.completed_at),"
                            + "br.outcome,br.winner_account_id,bp.seat,br.account_a_raw,br.account_b_raw,"
                            + "br.account_a_adjusted,br.account_b_adjusted,left(opp.public_alias_snapshot,90) "
                            + "FROM minduel.battle b "
                            + "JOIN minduel.battle_participant bp ON bp.battle_id=b.id AND bp.account_id=? "
                            + "JOIN minduel.battle_participant opp ON opp.battle_id=b.id AND opp.account_id<>? "
                            + "LEFT JOIN minduel.battle_result br ON br.battle_id=b.id "
                            + "JOIN minduel.competition_localisation cl ON cl.competition_version_id=b.competition_version_id "
                            + "WHERE b.state IN ('COMPLETED','TERMINATED','CANCELLED') "
                            + "AND (COALESCE(br.finalised_at,b.completed_at),b.id)<(?,?) "
                            + "ORDER BY COALESCE(br.finalised_at,b.completed_at) DESC,b.id DESC LIMIT ?",
                    (rs, row) -> {
                        String seat = rs.getString(7);
                        int raw = rs.getObject(8) == null ? 0 : rs.getInt("account_a_raw");
                        int adjusted = rs.getObject(10) == null ? 0 : rs.getInt("account_a_adjusted");
                        if ("B".equals(seat)) {
                            raw = rs.getObject(9) == null ? 0 : rs.getInt("account_b_raw");
                            adjusted = rs.getObject(11) == null ? 0 : rs.getInt("account_b_adjusted");
                        }
                        UUID winner = rs.getObject(6, UUID.class);
                        HistoryResult.Outcome outcome = rs.getString(5) == null
                                ? HistoryResult.Outcome.CANCELLED
                                : winner == null
                                        ? HistoryResult.Outcome.DRAW
                                        : winner.equals(accountId)
                                                ? HistoryResult.Outcome.WIN
                                                : HistoryResult.Outcome.LOSS;
                        return new HistoryResult.HistoryBattle(
                                rs.getObject(1, UUID.class),
                                rs.getObject(2, UUID.class),
                                rs.getString(3),
                                rs.getObject(4, OffsetDateTime.class),
                                outcome,
                                java.math.BigDecimal.valueOf(raw),
                                java.math.BigDecimal.valueOf(adjusted),
                                rs.getString(12));
                    },
                    accountId,
                    accountId,
                    before.date(),
                    before.battleId(),
                    query.limit() + 1);
            boolean more = rows.size() > query.limit();
            List<HistoryResult.HistoryBattle> page = more ? rows.subList(0, query.limit()) : rows;
            String cursor = more
                    ? HistoryCursor.encode(page.getLast().date(), page.getLast().battleId())
                    : null;
            return new HistoryResult(page, cursor);
        };
    }

    @Bean
    CompetitionOptionsPort competitionOptionsPort(JdbcTemplate jdbc) {
        return (battleId, accountAId, accountBId, language) -> jdbc.query(
                "SELECT cv.id FROM minduel.competition_version cv "
                        + "JOIN minduel.competition c ON c.id=cv.competition_id "
                        + "WHERE cv.lifecycle='ACTIVE' AND cv.language=? AND c.retired_at IS NULL "
                        + "AND cv.approver_id IS NOT NULL AND cv.activated_at<=now() "
                        + "ORDER BY md5(cv.id::text || ?), cv.id LIMIT 4",
                (rs, row) -> rs.getObject(1, UUID.class),
                language,
                battleId.toString());
    }

    @Bean
    ProgressionAwardPort progressionAwardPort(JdbcTemplate jdbc, AwardExperienceUseCase awards) {
        return (battleId, accountId, isWinner, ruleVersion) -> {
            int adjustedScore = isWinner
                    ? jdbc.queryForObject(
                            "SELECT CASE WHEN bp.seat='A' THEN br.account_a_adjusted "
                                    + "ELSE br.account_b_adjusted END "
                                    + "FROM minduel.battle_result br "
                                    + "JOIN minduel.battle_participant bp ON bp.battle_id=br.battle_id "
                                    + "WHERE br.battle_id=? AND bp.account_id=?",
                            Integer.class,
                            battleId,
                            accountId)
                    : 0;
            AwardExperienceUseCase.AwardResult result = awards.award(new AwardExperienceUseCase.AwardCommand(
                    battleId,
                    accountId,
                    isWinner ? OutcomeClass.WINNER : OutcomeClass.LOSER,
                    adjustedScore,
                    ruleVersion));
            return new ProgressionAwardPort.ProgressionSnapshot(
                    accountId,
                    result.previousTotal().value(),
                    result.appliedAmount(),
                    result.newVisibleTotal().value(),
                    result.title().stableKey(),
                    !result.alreadyAwarded() && result.appliedAmount().signum() > 0);
        };
    }

    @Bean
    ReportContextPort reportContextPort(JdbcTemplate jdbc) {
        return new ReportContextPort() {
            @Override
            public Optional<UUID> resolveTargetAccountId(UUID publicId) {
                List<UUID> ids = jdbc.query(
                        "SELECT account_id FROM minduel.participant_profile WHERE account_id=? "
                                + "UNION SELECT account_id FROM minduel.battle_participant WHERE id=? LIMIT 1",
                        (rs, row) -> rs.getObject(1, UUID.class),
                        publicId,
                        publicId);
                return ids.stream().findFirst();
            }

            @Override
            public boolean canReportInBattle(UUID reporter, UUID battleId, UUID target) {
                return pairInBattle(reporter, battleId, target, false);
            }

            @Override
            public boolean canReportInHistory(UUID reporter, UUID battleId, UUID target) {
                return pairInBattle(reporter, battleId, target, true);
            }

            @Override
            public boolean canReportProfile(UUID reporter, UUID target) {
                return !reporter.equals(target)
                        && Boolean.TRUE.equals(jdbc.queryForObject(
                                "SELECT EXISTS (SELECT 1 FROM minduel.participant_profile p "
                                        + "JOIN minduel.account a ON a.id=p.account_id "
                                        + "WHERE p.account_id=? AND a.status NOT IN ('DELETED','DELETION_PENDING'))",
                                Boolean.class,
                                target));
            }

            private boolean pairInBattle(UUID reporter, UUID battleId, UUID target, boolean terminalOnly) {
                return Boolean.TRUE.equals(jdbc.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM minduel.battle b "
                                + "JOIN minduel.battle_participant r ON r.battle_id=b.id AND r.account_id=? "
                                + "JOIN minduel.battle_participant t ON t.battle_id=b.id AND t.account_id=? "
                                + "WHERE b.id=? AND (?=false OR b.state IN ('COMPLETED','TERMINATED','CANCELLED'))) ",
                        Boolean.class,
                        reporter,
                        target,
                        battleId,
                        terminalOnly));
            }
        };
    }

    @Bean
    SensitiveNoteCipher sensitiveNoteCipher(RuntimeProperties.Authentication authentication) {
        byte[] key = Base64.getDecoder().decode(authentication.identityEncryptionKey());
        if (key.length != 32) {
            throw new IllegalStateException("identity encryption key must decode to 32 bytes");
        }
        return new AesGcmSensitiveNoteCipher(key);
    }

    @Bean
    ModeratorAuthorityPort moderatorAuthorityPort(
            JdbcTemplate jdbc, StringRedisTemplate redis, OutboxRepository outbox, Clock clock) {
        return new ModeratorAuthorityPort() {
            @Override
            public boolean isModerator(UUID accountId) {
                return Boolean.TRUE.equals(jdbc.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM minduel.local_admin_identity ai "
                                + "JOIN minduel.local_admin_role ar ON ar.admin_identity_id=ai.id "
                                + "JOIN minduel.account a ON a.id=ai.id "
                                + "WHERE ai.id=? AND ai.active AND a.status='ACTIVE' "
                                + "AND ar.role IN ('MODERATOR','TRUST_SAFETY_LEAD','SYSTEM_ADMINISTRATOR'))",
                        Boolean.class,
                        accountId));
            }

            @Override
            public void revokeAccessWhereNecessary(UUID target, ModerationAction.Type type) {
                String status =
                        switch (type) {
                            case INFORMATION, WARNING -> null;
                            case RESTRICTION -> "RESTRICTED";
                            case SUSPENSION -> "SUSPENDED";
                            case PERMANENT_BAN -> "BANNED";
                        };
                if (status == null) return;
                Instant now = clock.instant();
                jdbc.update("UPDATE minduel.account SET status=?,updated_at=? WHERE id=?", status, now, target);
                jdbc.update(
                        "UPDATE minduel.session SET revoked_at=COALESCE(revoked_at,?) WHERE account_id=? AND revoked_at IS NULL",
                        now,
                        target);
                redis.delete("presence:" + target);
                redis.delete("live-context:" + target);
            }

            @Override
            public void notifyUserOfAction(UUID target, UUID actionId, String actionType, String reasonCode) {
                Instant now = clock.instant();
                outbox.insert(OutboxEvent.create(
                        "moderation-action",
                        actionId,
                        "MODERATION_ACTION_NOTICE",
                        1,
                        Map.of(
                                "recipientAccountId",
                                target.toString(),
                                "actionId",
                                actionId.toString(),
                                "actionType",
                                actionType,
                                "reasonCode",
                                reasonCode),
                        now,
                        now));
            }
        };
    }

    @Bean
    SafetyOperationalAlertPort safetyOperationalAlertPort(OutboxRepository outbox, Clock clock) {
        return new SafetyOperationalAlertPort() {
            @Override
            public void alertCriticalCaseBreach(UUID caseId, Duration age, Duration sla) {
                publish(
                        caseId,
                        "CRITICAL_CASE_SLA_BREACH",
                        Map.of("ageSeconds", age.toSeconds(), "slaSeconds", sla.toSeconds()));
            }

            @Override
            public void alertOrdinaryBacklogBreach(int openCount, int threshold) {
                publish(
                        UUID.nameUUIDFromBytes("ordinary-backlog".getBytes(StandardCharsets.UTF_8)),
                        "SAFETY_BACKLOG_BREACH",
                        Map.of("openCount", openCount, "threshold", threshold));
            }

            @Override
            public void alertQueueSlaBreach(String priority, int breachedCount) {
                publish(
                        UUID.nameUUIDFromBytes(("queue:" + priority).getBytes(StandardCharsets.UTF_8)),
                        "SAFETY_QUEUE_SLA_BREACH",
                        Map.of("priority", priority, "breachedCount", breachedCount));
            }

            private void publish(UUID id, String type, Map<String, Object> payload) {
                Instant now = clock.instant();
                outbox.insert(OutboxEvent.create("safety-operations", id, type, 1, payload, now, now));
            }
        };
    }

    static final class AesGcmSensitiveNoteCipher implements SensitiveNoteCipher {
        private static final byte FORMAT_VERSION = 1;
        private static final int NONCE_BYTES = 12;
        private final SecretKeySpec key;
        private final SecureRandom random = new SecureRandom();

        AesGcmSensitiveNoteCipher(byte[] key) {
            this.key = new SecretKeySpec(key.clone(), "AES");
        }

        @Override
        public byte[] encrypt(String plaintext) {
            if (plaintext == null || plaintext.isBlank()) return null;
            byte[] nonce = new byte[NONCE_BYTES];
            random.nextBytes(nonce);
            try {
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, nonce));
                byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
                return ByteBuffer.allocate(1 + nonce.length + ciphertext.length)
                        .put(FORMAT_VERSION)
                        .put(nonce)
                        .put(ciphertext)
                        .array();
            } catch (GeneralSecurityException ex) {
                throw new IllegalStateException("report note encryption failed", ex);
            }
        }
    }

    private static BattleParticipant participant(BattleAggregate aggregate, UUID accountId) {
        return aggregate.participants().stream()
                .filter(p -> p.accountId().equals(accountId))
                .findFirst()
                .orElseThrow();
    }

    private static BattleSnapshotResult.State snapshotState(BattleAggregate aggregate) {
        BattleState state = aggregate.state();
        if (state == BattleState.COMPLETED || state == BattleState.FINALISING) {
            return BattleSnapshotResult.State.COMPLETED;
        }
        if (state == BattleState.TERMINATED) {
            return BattleSnapshotResult.State.CANCELLED;
        }
        if (!state.allowsRoundPlay()) {
            return BattleSnapshotResult.State.LOBBY;
        }
        BattleAggregate.RoundRuntimeState round = aggregate.persistedState().currentRound();
        if (round != null) {
            RoundState roundState = RoundState.valueOf(round.roundState());
            if (roundState == RoundState.FIRST_SCORE
                    || roundState == RoundState.SECOND_SCORE
                    || roundState == RoundState.FAIRNESS) {
                return BattleSnapshotResult.State.SCORING;
            }
        }
        return BattleSnapshotResult.State.ACTIVE;
    }

    private static OffsetDateTime deadline(BattleAggregate aggregate, JdbcTemplate jdbc) {
        BattleAggregate.RoundRuntimeState round = aggregate.persistedState().currentRound();
        Instant deadline = null;
        if (round != null) {
            deadline = round.answerDeadline();
            if (deadline == null) deadline = round.discussionDeadline();
            if (deadline == null) deadline = round.readinessDeadline();
        }
        if (deadline == null && aggregate.state().allowsRoundPlay()) {
            List<Instant> due = jdbc.query(
                    "SELECT fire_at FROM minduel.battle_deadline WHERE battle_id=? AND cancelled=false "
                            + "ORDER BY fire_at LIMIT 1",
                    (rs, rowNumber) -> rs.getTimestamp(1).toInstant(),
                    aggregate.battleId());
            Instant deterministicStart = aggregate.startedAt() == null ? aggregate.createdAt() : aggregate.startedAt();
            deadline = due.stream().findFirst().orElse(deterministicStart.plus(BattleAggregate.DEFAULT_ANSWER_TIMER));
        }
        return deadline == null ? null : OffsetDateTime.ofInstant(deadline, ZoneOffset.UTC);
    }

    private record HistoryCursor(OffsetDateTime date, UUID battleId) {
        private static HistoryCursor parse(String raw) {
            if (raw == null) {
                return new HistoryCursor(
                        OffsetDateTime.ofInstant(Instant.ofEpochSecond(253402300799L), ZoneOffset.UTC),
                        new UUID(-1L, -1L));
            }
            try {
                String decoded = new String(Base64.getUrlDecoder().decode(raw), StandardCharsets.UTF_8);
                int separator = decoded.lastIndexOf('|');
                return new HistoryCursor(
                        OffsetDateTime.parse(decoded.substring(0, separator)),
                        UUID.fromString(decoded.substring(separator + 1)));
            } catch (RuntimeException ex) {
                throw new IllegalArgumentException("invalid history cursor", ex);
            }
        }

        private static String encode(OffsetDateTime date, UUID battleId) {
            return Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString((date + "|" + battleId).getBytes(StandardCharsets.UTF_8));
        }
    }
}
