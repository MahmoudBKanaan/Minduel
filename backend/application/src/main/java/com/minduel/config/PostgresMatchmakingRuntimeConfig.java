package com.minduel.config;

import com.minduel.matchmaking.application.CompetitionScoreCalculator.AvailabilityBucket;
import com.minduel.matchmaking.application.MatchCandidate;
import com.minduel.matchmaking.application.QuestionCandidate;
import com.minduel.matchmaking.application.port.ApproximateVectorCandidatePort;
import com.minduel.matchmaking.application.port.AssessmentVectorPort;
import com.minduel.matchmaking.application.port.BattleQuestionSetPort;
import com.minduel.matchmaking.application.port.CompetitionJoinabilityPort;
import com.minduel.matchmaking.application.port.CompetitionRecommendationPort;
import com.minduel.matchmaking.application.port.ContentBoundaryPort;
import com.minduel.matchmaking.application.port.ExactPartitionCandidatePort;
import com.minduel.matchmaking.application.port.PairExclusionPort;
import com.minduel.matchmaking.application.port.QuestionCandidatePort;
import com.minduel.matchmaking.domain.QueuePartition;
import com.minduel.matchmaking.infrastructure.redis.RedisQueueCommands;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

/** PostgreSQL-backed matchmaking gates, persisted-vector retrieval, and question-set audit state. */
@Configuration(proxyBeanMethods = false)
class PostgresMatchmakingRuntimeConfig {
    private static final int REQUIRED_QUESTIONS = 10;
    private static final int MAX_EXACT_SCAN = 10_000;

    @Bean
    @Primary
    AssessmentVectorPort assessmentVectorPort(JdbcTemplate jdbc) {
        return new AssessmentVectorPort() {
            @Override
            public boolean hasRequiredGameBatch(UUID accountId) {
                return Boolean.TRUE.equals(jdbc.queryForObject(
                        "SELECT minduel.assessment_game_ready(?)", Boolean.class, accountId));
            }

            @Override
            public boolean hasOwnerConfiguredAssessment() {
                return count(jdbc, "SELECT count(*) FROM minduel.assessment_version "
                        + "WHERE lifecycle='ACTIVE' AND expected_items=128 AND algorithm_version='acp2-mean-v1'") == 1;
            }

            @Override
            public boolean hasCompleteEligibleVector(UUID accountId) {
                return count(
                                jdbc,
                                "SELECT count(*) FROM minduel.affinity_vector WHERE account_id=? "
                                        + "AND superseded_at IS NULL AND matching_enabled "
                                        + "AND cardinality(confidence_values)=32 "
                                        + "AND NOT jsonb_exists(quality_flags,'blocking')",
                                accountId)
                        == 1;
            }

            @Override
            public boolean hasProductionApprovedAssessmentAndVectorVersion() {
                // The current schema has no signed-manifest approval column. ACTIVE alone is not
                // equivalent to PRODUCTION_APPROVED, so this commercial gate deliberately fails closed.
                return false;
            }
        };
    }

    @Bean
    CompetitionJoinabilityPort competitionJoinabilityPort(JdbcTemplate jdbc) {
        return (competitionId, language) -> {
            List<String> rows = jdbc.query(
                    "SELECT language FROM minduel.competition_version WHERE id=? AND lifecycle='ACTIVE'",
                    (rs, row) -> rs.getString(1).strip(),
                    competitionId);
            if (rows.isEmpty()) {
                return CompetitionJoinabilityPort.Outcome.NOT_JOINABLE;
            }
            if (!rows.getFirst().equalsIgnoreCase(language)) {
                return CompetitionJoinabilityPort.Outcome.LANGUAGE_MISMATCH;
            }
            int activeQuestions = count(
                    jdbc,
                    "SELECT count(*) FROM minduel.competition_question cq "
                            + "JOIN minduel.question_version qv ON qv.id=cq.question_version_id "
                            + "WHERE cq.competition_version_id=? AND qv.lifecycle='ACTIVE' AND qv.language=?",
                    competitionId,
                    language.toLowerCase(Locale.ROOT));
            return activeQuestions >= REQUIRED_QUESTIONS
                    ? CompetitionJoinabilityPort.Outcome.JOINABLE
                    : CompetitionJoinabilityPort.Outcome.NOT_JOINABLE;
        };
    }

    @Bean
    ContentBoundaryPort contentBoundaryPort(JdbcTemplate jdbc) {
        return (accountId, boundaries) -> boundaries == null
                || boundaries.isEmpty()
                || count(
                                jdbc,
                                "SELECT count(*) FROM minduel.content_boundary WHERE account_id=? "
                                        + "AND excluded AND boundary_code = ANY (?::text[])",
                                accountId,
                                postgresTextArray(boundaries))
                        == 0;
    }

    @Bean
    PairExclusionPort pairExclusionPort(JdbcTemplate jdbc) {
        return new PairExclusionPort() {
            @Override
            public boolean isBlocked(UUID a, UUID b) {
                return count(
                                jdbc,
                                "SELECT count(*) FROM minduel.block_edge WHERE removed_at IS NULL AND "
                                        + "((blocker_account_id=? AND blocked_account_id=?) OR "
                                        + "(blocker_account_id=? AND blocked_account_id=?))",
                                a,
                                b,
                                b,
                                a)
                        > 0;
            }

            @Override
            public boolean isSeverePairExcluded(UUID a, UUID b) {
                UUID low = a.compareTo(b) < 0 ? a : b;
                UUID high = a.compareTo(b) < 0 ? b : a;
                return count(
                                jdbc,
                                "SELECT count(*) FROM minduel.pair_exclusion WHERE account_low=? AND account_high=? "
                                        + "AND active AND (expires_at IS NULL OR expires_at>now())",
                                low,
                                high)
                        > 0;
            }
        };
    }

    @Bean
    ExactPartitionCandidatePort exactPartitionCandidatePort(RedisQueueCommands redis, JdbcTemplate jdbc, Clock clock) {
        return new ExactPartitionCandidatePort() {
            @Override
            public List<MatchCandidate> listEligibleInPartition(QueuePartition partition, UUID seeker) {
                Instant now = clock.instant();
                return redis
                        .zRangeByScore(
                                partition.key(), Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, MAX_EXACT_SCAN)
                        .stream()
                        .map(PostgresMatchmakingRuntimeConfig::uuidOrNull)
                        .filter(id -> id != null && !id.equals(seeker))
                        .map(id -> candidate(redis, jdbc, partition, seeker, id, now))
                        .flatMap(Optional::stream)
                        .toList();
            }

            @Override
            public long partitionSize(QueuePartition partition) {
                return redis.zCard(partition.key());
            }
        };
    }

    @Bean
    ApproximateVectorCandidatePort approximateVectorCandidatePort(
            RedisQueueCommands redis, JdbcTemplate jdbc, Clock clock) {
        return (partition, seeker, vector, limit) -> {
            if (limit < 1 || limit > 1_000) {
                throw new IllegalArgumentException("limit must be 1..1000");
            }
            List<UUID> queued = redis
                    .zRangeByScore(
                            partition.key(), Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, MAX_EXACT_SCAN * 3)
                    .stream()
                    .map(PostgresMatchmakingRuntimeConfig::uuidOrNull)
                    .filter(id -> id != null && !id.equals(seeker))
                    .toList();
            if (queued.isEmpty()) {
                return List.of();
            }
            String ids = postgresUuidArray(queued);
            String vectorLiteral = vectorLiteral(vector);
            List<UUID> nearest = jdbc.query(
                    "SELECT account_id FROM minduel.affinity_vector WHERE superseded_at IS NULL "
                            + "AND matching_enabled AND account_id = ANY (?::uuid[]) "
                            + "ORDER BY values <=> ?::vector LIMIT ?",
                    (rs, row) -> rs.getObject(1, UUID.class),
                    ids,
                    vectorLiteral,
                    limit);
            Instant now = clock.instant();
            return nearest.stream()
                    .map(id -> candidate(redis, jdbc, partition, seeker, id, now))
                    .flatMap(Optional::stream)
                    .toList();
        };
    }

    @Bean
    CompetitionRecommendationPort competitionRecommendationPort(JdbcTemplate jdbc) {
        return new CompetitionRecommendationPort() {
            @Override
            public List<CompetitionOption> listRecommendable(String language, UUID a, UUID b) {
                return load(language, a, b, false);
            }

            @Override
            public Optional<CompetitionOption> approvedNeutralFallback(String language) {
                return load(language, null, null, true).stream().findFirst();
            }

            private List<CompetitionOption> load(String language, UUID a, UUID b, boolean neutralOnly) {
                String sql = "SELECT cv.id, cvv.values::text, count(DISTINCT qv.id), "
                        + "CASE WHEN ?::uuid IS NULL THEN 0 ELSE count(DISTINCT qe.question_version_id) END "
                        + "FROM minduel.competition_version cv JOIN minduel.competition_vector cvv ON cvv.competition_version_id=cv.id "
                        + "JOIN minduel.competition_question cq ON cq.competition_version_id=cv.id "
                        + "JOIN minduel.question_version qv ON qv.id=cq.question_version_id AND qv.lifecycle='ACTIVE' "
                        + "JOIN minduel.question_affinity_target qat ON qat.question_version_id=qv.id "
                        + "LEFT JOIN minduel.question_exposure qe ON qe.question_version_id=qv.id "
                        + "AND qe.exposed_at>now()-interval '30 days' AND qe.account_id IN (?::uuid,?::uuid) "
                        + "WHERE cv.lifecycle='ACTIVE' AND cv.language=? AND cv.safety_class NOT IN ('RESTRICTED','BLOCKED') "
                        + "GROUP BY cv.id,cvv.values HAVING count(DISTINCT qv.id)>=10 "
                        + (neutralOnly ? "AND bool_and(qat.neutral) " : "")
                        + "ORDER BY cv.activated_at DESC";
                UUID sentinel = new UUID(0L, 0L);
                UUID actorA = a == null ? sentinel : a;
                UUID actorB = b == null ? sentinel : b;
                return jdbc.query(
                        sql,
                        (rs, row) -> {
                            int questions = rs.getInt(3);
                            int seen = rs.getInt(4);
                            BigDecimal seenPenalty = BigDecimal.valueOf(
                                            Math.min(0.25d, seen / (double) questions * 0.25d))
                                    .setScale(6, RoundingMode.HALF_EVEN);
                            BigDecimal novelty = BigDecimal.ONE
                                    .subtract(BigDecimal.valueOf(Math.min(1d, seen / (double) questions)))
                                    .setScale(6, RoundingMode.HALF_EVEN);
                            return new CompetitionOption(
                                    rs.getObject(1, UUID.class),
                                    language,
                                    parseVector(rs.getString(2)),
                                    novelty,
                                    new BigDecimal("0.500000"),
                                    AvailabilityBucket.EMPTY,
                                    seenPenalty,
                                    false,
                                    false,
                                    questions);
                        },
                        a,
                        actorA,
                        actorB,
                        language.toLowerCase(Locale.ROOT));
            }
        };
    }

    @Bean
    BattleQuestionSetPort battleQuestionSetPort(JdbcTemplate jdbc) {
        return (battleId, competitionId, questionIds, formulaVersion, seedFingerprint) -> {
            if (questionIds.size() != REQUIRED_QUESTIONS
                    || Set.copyOf(questionIds).size() != REQUIRED_QUESTIONS) {
                throw new IllegalArgumentException("question set must contain exactly ten unique versions");
            }
            try {
                jdbc.update(
                        "INSERT INTO minduel.question_set(id,battle_id,competition_version_id,protected_seed_reference,"
                                + "selection_version,formula_version,question_version_ids) "
                                + "VALUES (?,?,?,?,'ten-question-v1',?,?::uuid[])",
                        UUID.randomUUID(),
                        battleId,
                        competitionId,
                        seedFingerprint,
                        formulaVersion,
                        postgresUuidArray(questionIds));
            } catch (DuplicateKeyException duplicate) {
                Integer same = jdbc.queryForObject(
                        "SELECT count(*) FROM minduel.question_set WHERE battle_id=? AND competition_version_id=? "
                                + "AND protected_seed_reference=? AND question_version_ids=?::uuid[]",
                        Integer.class,
                        battleId,
                        competitionId,
                        seedFingerprint,
                        postgresUuidArray(questionIds));
                if (same == null || same != 1) {
                    throw duplicate;
                }
            }
        };
    }

    @Bean
    QuestionCandidatePort questionCandidatePort(JdbcTemplate jdbc) {
        return (competitionId, language, accountA, accountB) -> jdbc.query(
                "SELECT qv.id,qv.question_id,qv.difficulty,qv.safety_class,qv.scoring_guidance,"
                        + "qat.values::text,qat.neutral,ARRAY(SELECT jsonb_array_elements_text(ql.tags)),"
                        + "count(DISTINCT qe.question_version_id) "
                        + "FROM minduel.competition_question cq "
                        + "JOIN minduel.question_version qv ON qv.id=cq.question_version_id "
                        + "JOIN minduel.question_localisation ql ON ql.question_version_id=qv.id "
                        + "JOIN minduel.question_affinity_target qat ON qat.question_version_id=qv.id "
                        + "LEFT JOIN minduel.question_exposure qe ON qe.question_version_id=qv.id "
                        + "AND qe.exposed_at>now()-interval '30 days' AND qe.account_id IN (?,?) "
                        + "WHERE cq.competition_version_id=? AND qv.lifecycle='ACTIVE' AND qv.language=? "
                        + "GROUP BY qv.id,qat.values,qat.neutral,ql.tags ORDER BY qv.id",
                (rs, row) -> {
                    String[] tagsArray = (String[]) rs.getArray(8).getArray();
                    List<String> tags = List.of(tagsArray);
                    Set<String> boundaries = tags.stream()
                            .filter(tag -> tag.startsWith("boundary:"))
                            .map(tag -> tag.substring("boundary:".length()))
                            .collect(java.util.stream.Collectors.toUnmodifiableSet());
                    int seen = rs.getInt(9);
                    return new QuestionCandidate(
                            rs.getObject(1, UUID.class),
                            rs.getObject(2, UUID.class),
                            language,
                            true,
                            true,
                            !Set.of("RESTRICTED", "BLOCKED")
                                    .contains(rs.getString(4).toUpperCase(Locale.ROOT)),
                            !rs.getString(5).isBlank(),
                            boundaries,
                            difficultyBand(rs.getString(3)),
                            tags,
                            rs.getBoolean(7) ? zeroVector() : parseVector(rs.getString(6)),
                            seen == 0 ? BigDecimal.ONE : BigDecimal.ZERO);
                },
                accountA,
                accountB,
                competitionId,
                language.toLowerCase(Locale.ROOT));
    }

    private static Optional<MatchCandidate> candidate(
            RedisQueueCommands redis,
            JdbcTemplate jdbc,
            QueuePartition partition,
            UUID seeker,
            UUID candidate,
            Instant now) {
        Optional<Double> score = redis.zScore(partition.key(), candidate.toString());
        if (score.isEmpty()) {
            return Optional.empty();
        }
        Instant joined = Instant.ofEpochMilli(score.get().longValue());
        BigDecimal confidence = jdbc.query(
                "SELECT avg(value)::numeric FROM minduel.affinity_vector, "
                        + "LATERAL unnest(confidence_values) value WHERE account_id=? AND superseded_at IS NULL",
                rs -> rs.next() && rs.getBigDecimal(1) != null
                        ? rs.getBigDecimal(1).setScale(6, RoundingMode.HALF_EVEN)
                        : BigDecimal.ZERO,
                candidate);
        int rematches = count(
                jdbc,
                "SELECT count(*) FROM minduel.recent_pairing "
                        + "WHERE account_low=LEAST(?::uuid,?::uuid) "
                        + "AND account_high=GREATEST(?::uuid,?::uuid)",
                seeker,
                candidate,
                seeker,
                candidate);
        return Optional.of(new MatchCandidate(
                candidate,
                partition,
                joined,
                Duration.between(joined, now).isNegative() ? Duration.ZERO : Duration.between(joined, now),
                confidence.max(BigDecimal.ZERO).min(BigDecimal.ONE),
                rematches,
                partition.protocolTier(),
                partition.competitionVersionId()));
    }

    private static int count(JdbcTemplate jdbc, String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private static UUID uuidOrNull(String value) {
        try {
            return UUID.fromString(value);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static BigDecimal[] parseVector(String raw) {
        String[] values = raw.substring(1, raw.length() - 1).split(",");
        if (values.length != 32) {
            throw new IllegalStateException("persisted vector must have 32 dimensions");
        }
        BigDecimal[] vector = new BigDecimal[32];
        for (int i = 0; i < values.length; i++) {
            vector[i] = new BigDecimal(values[i]);
        }
        return vector;
    }

    private static String vectorLiteral(BigDecimal[] vector) {
        if (vector == null || vector.length != 32) {
            throw new IllegalArgumentException("vector must have 32 dimensions");
        }
        return "["
                + String.join(
                        ",",
                        java.util.Arrays.stream(vector)
                                .map(BigDecimal::toPlainString)
                                .toList()) + "]";
    }

    private static String postgresUuidArray(List<UUID> values) {
        return "{" + String.join(",", values.stream().map(UUID::toString).toList()) + "}";
    }

    private static String postgresTextArray(List<String> values) {
        return "{"
                + String.join(
                        ",",
                        values.stream()
                                .map(value -> value.replace("\\", "\\\\").replace("\"", "\\\""))
                                .map(value -> "\"" + value + "\"")
                                .toList())
                + "}";
    }

    private static int difficultyBand(String difficulty) {
        return switch (difficulty.strip().toUpperCase(Locale.ROOT)) {
            case "VERY_EASY" -> 1;
            case "EASY" -> 2;
            case "HARD" -> 4;
            case "VERY_HARD" -> 5;
            default -> 3;
        };
    }

    private static BigDecimal[] zeroVector() {
        BigDecimal[] vector = new BigDecimal[32];
        java.util.Arrays.fill(vector, BigDecimal.ZERO);
        return vector;
    }
}
