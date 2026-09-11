package com.minduel.matchmaking.application;

import com.minduel.matchmaking.application.PairCentroidCalculator.PairCentroid;
import com.minduel.matchmaking.application.QuestionEligibilityFilter.EligibilityContext;
import com.minduel.matchmaking.application.QuestionScoreCalculator.QuestionScoreResult;
import com.minduel.matchmaking.application.QuestionScoreCalculator.ScoreContext;
import com.minduel.matchmaking.application.port.BattleQuestionSetPort;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Selects and persists exactly ten unique question versions before round one (KB §12.4).
 *
 * <p>Uses a protected server seed for unpredictable but auditable selection. The raw seed is never
 * disclosed to clients; only a one-way fingerprint may be stored for authorised audit reproduction.
 */
@Service
public class TenQuestionSetGenerator {
    public static final int SET_SIZE = 10;
    public static final double DEFAULT_TARGET_MEAN_DIFFICULTY = 3.0d;
    /** Prefer at least this many candidates after recent-exposure filtering. */
    public static final int DEFAULT_MIN_POOL_AFTER_RECENT = 10;

    private final BattleQuestionSetPort persistence;
    private final SecureRandom secureRandom;

    @org.springframework.beans.factory.annotation.Autowired
    public TenQuestionSetGenerator(BattleQuestionSetPort persistence) {
        this(persistence, new SecureRandom());
    }

    public TenQuestionSetGenerator(BattleQuestionSetPort persistence, SecureRandom secureRandom) {
        this.persistence = Objects.requireNonNull(persistence, "persistence");
        this.secureRandom = Objects.requireNonNull(secureRandom, "secureRandom");
    }

    public record GenerateCommand(
            UUID battleId,
            UUID competitionVersionId,
            String language,
            List<QuestionCandidate> pool,
            PairCentroid pairCentroid,
            BigDecimal[] competitionVector,
            Set<String> participantABoundaries,
            Set<String> participantBBoundaries,
            Set<UUID> recentlyExposedQuestionIds,
            double targetMeanDifficulty) {
        public GenerateCommand {
            Objects.requireNonNull(battleId, "battleId");
            Objects.requireNonNull(competitionVersionId, "competitionVersionId");
            Objects.requireNonNull(language, "language");
            pool = List.copyOf(Objects.requireNonNull(pool, "pool"));
            Objects.requireNonNull(pairCentroid, "pairCentroid");
            Objects.requireNonNull(competitionVector, "competitionVector");
            competitionVector = Arrays.copyOf(competitionVector, competitionVector.length);
            participantABoundaries =
                    Set.copyOf(Objects.requireNonNull(participantABoundaries, "participantABoundaries"));
            participantBBoundaries =
                    Set.copyOf(Objects.requireNonNull(participantBBoundaries, "participantBBoundaries"));
            recentlyExposedQuestionIds =
                    Set.copyOf(Objects.requireNonNull(recentlyExposedQuestionIds, "recentlyExposed"));
            if (targetMeanDifficulty < 1.0d || targetMeanDifficulty > 5.0d) {
                throw new IllegalArgumentException("targetMeanDifficulty out of range");
            }
        }

        @Override
        public BigDecimal[] competitionVector() {
            return Arrays.copyOf(competitionVector, competitionVector.length);
        }
    }

    public record GeneratedQuestionSet(
            UUID battleId,
            List<UUID> questionVersionIds,
            List<QuestionCandidate> questions,
            String formulaVersion,
            String seedFingerprint,
            byte[] protectedSeed) {
        public GeneratedQuestionSet {
            Objects.requireNonNull(battleId, "battleId");
            questionVersionIds = List.copyOf(Objects.requireNonNull(questionVersionIds, "questionVersionIds"));
            questions = List.copyOf(Objects.requireNonNull(questions, "questions"));
            Objects.requireNonNull(formulaVersion, "formulaVersion");
            Objects.requireNonNull(seedFingerprint, "seedFingerprint");
            // protectedSeed retained only for server-side audit reproduction in this process;
            // must not be serialised to clients.
            Objects.requireNonNull(protectedSeed, "protectedSeed");
            protectedSeed = Arrays.copyOf(protectedSeed, protectedSeed.length);
            if (questionVersionIds.size() != SET_SIZE || questions.size() != SET_SIZE) {
                throw new IllegalArgumentException("set must contain exactly ten questions");
            }
        }

        @Override
        public byte[] protectedSeed() {
            return Arrays.copyOf(protectedSeed, protectedSeed.length);
        }

        /** Client-safe view without the raw seed. */
        public ClientSafeSet toClientSafe() {
            return new ClientSafeSet(battleId, questionVersionIds, formulaVersion, seedFingerprint);
        }
    }

    public record ClientSafeSet(
            UUID battleId, List<UUID> questionVersionIds, String formulaVersion, String seedFingerprint) {
        public ClientSafeSet {
            questionVersionIds = List.copyOf(questionVersionIds);
        }
    }

    /**
     * Filters, ranks with a protected seed, selects ten unique versions, balances difficulty/topic,
     * and persists before round one.
     */
    public GeneratedQuestionSet generate(GenerateCommand command) {
        Objects.requireNonNull(command, "command");
        byte[] seed = new byte[32];
        secureRandom.nextBytes(seed);
        return generateWithProtectedSeed(command, seed, true);
    }

    /**
     * Offline / audit reproduction using a known protected seed. Does not accept client-supplied
     * seeds through public APIs — callers must be authorised audit tooling only.
     *
     * @param persist whether to write the set via {@link BattleQuestionSetPort}
     */
    public GeneratedQuestionSet generateWithProtectedSeed(
            GenerateCommand command, byte[] protectedSeed, boolean persist) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(protectedSeed, "protectedSeed");
        if (protectedSeed.length < 8) {
            throw new IllegalArgumentException("protectedSeed too short");
        }
        byte[] seed = Arrays.copyOf(protectedSeed, protectedSeed.length);
        String fingerprint = sha256Hex(seed);

        List<QuestionCandidate> selected = selectTen(command, seed);
        List<UUID> versionIds =
                selected.stream().map(QuestionCandidate::questionVersionId).toList();

        if (persist) {
            persistence.persistTenQuestionSet(
                    command.battleId(),
                    command.competitionVersionId(),
                    versionIds,
                    QuestionScoreCalculator.FORMULA_VERSION,
                    fingerprint);
        }

        return new GeneratedQuestionSet(
                command.battleId(), versionIds, selected, QuestionScoreCalculator.FORMULA_VERSION, fingerprint, seed);
    }

    private static List<QuestionCandidate> selectTen(GenerateCommand command, byte[] seed) {
        EligibilityContext eligibility = new EligibilityContext(
                command.language(),
                command.competitionVersionId(),
                command.participantABoundaries(),
                command.participantBBoundaries(),
                Set.of(),
                Set.of(),
                command.recentlyExposedQuestionIds(),
                DEFAULT_MIN_POOL_AFTER_RECENT);

        List<QuestionCandidate> eligible = QuestionEligibilityFilter.filterAll(command.pool(), eligibility);
        if (eligible.size() < SET_SIZE) {
            throw new IllegalStateException("insufficient eligible questions: " + eligible.size() + " < " + SET_SIZE);
        }

        List<QuestionCandidate> working = new ArrayList<>(eligible);
        Collections.shuffle(working, new java.util.Random(longFromSeed(seed)));

        List<QuestionCandidate> selected = new ArrayList<>(SET_SIZE);
        Set<UUID> selectedQuestionIds = new LinkedHashSet<>();
        Set<UUID> selectedVersionIds = new LinkedHashSet<>();

        while (selected.size() < SET_SIZE) {
            EligibilityContext roundContext = new EligibilityContext(
                    command.language(),
                    command.competitionVersionId(),
                    command.participantABoundaries(),
                    command.participantBBoundaries(),
                    selectedQuestionIds,
                    selectedVersionIds,
                    command.recentlyExposedQuestionIds(),
                    Math.max(1, SET_SIZE - selected.size()));

            List<QuestionCandidate> remaining = new ArrayList<>();
            for (QuestionCandidate c : working) {
                if (QuestionEligibilityFilter.evaluate(c, roundContext, true).allowed()) {
                    remaining.add(c);
                }
            }
            if (remaining.size() < SET_SIZE - selected.size()) {
                remaining.clear();
                for (QuestionCandidate c : working) {
                    if (QuestionEligibilityFilter.evaluate(c, roundContext, false)
                            .allowed()) {
                        remaining.add(c);
                    }
                }
            }
            if (remaining.isEmpty()) {
                throw new IllegalStateException("cannot complete ten-question set");
            }

            ScoreContext scoreContext = new ScoreContext(
                    command.pairCentroid(), command.competitionVector(), selected, command.targetMeanDifficulty());

            QuestionCandidate best = null;
            BigDecimal bestScore = null;
            for (QuestionCandidate c : remaining) {
                QuestionScoreResult scored = QuestionScoreCalculator.score(c, scoreContext);
                if (best == null || scored.questionScore().compareTo(bestScore) > 0) {
                    best = c;
                    bestScore = scored.questionScore();
                }
            }
            selected.add(best);
            selectedQuestionIds.add(best.questionId());
            selectedVersionIds.add(best.questionVersionId());
        }
        return selected;
    }

    public static String sha256Hex(byte[] seed) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(seed));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 required", ex);
        }
    }

    static long longFromSeed(byte[] seed) {
        long v = 0;
        for (int i = 0; i < 8 && i < seed.length; i++) {
            v = (v << 8) | (seed[i] & 0xffL);
        }
        return v;
    }
}
