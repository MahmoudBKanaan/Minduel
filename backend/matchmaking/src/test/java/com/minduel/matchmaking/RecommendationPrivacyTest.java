package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.ActorContext;
import com.minduel.matchmaking.application.CompetitionScoreCalculator.AvailabilityBucket;
import com.minduel.matchmaking.application.CompetitionVoteService;
import com.minduel.matchmaking.application.CompetitionVoteService.CastVoteCommand;
import com.minduel.matchmaking.application.CompetitionVoteService.NegotiationView;
import com.minduel.matchmaking.application.CompetitionVoteService.OpenNegotiationCommand;
import com.minduel.matchmaking.application.CompetitionVoteService.VoteValue;
import com.minduel.matchmaking.application.PairCentroidCalculator;
import com.minduel.matchmaking.application.RecommendCompetitionsUseCase;
import com.minduel.matchmaking.application.RecommendCompetitionsUseCase.RecommendCommand;
import com.minduel.matchmaking.application.RecommendCompetitionsUseCase.RecommendResult;
import com.minduel.matchmaking.application.RecommendCompetitionsUseCase.RecommendedCompetition;
import com.minduel.matchmaking.application.TenQuestionSetGenerator;
import com.minduel.matchmaking.application.TenQuestionSetGenerator.ClientSafeSet;
import com.minduel.matchmaking.application.TenQuestionSetGenerator.GenerateCommand;
import com.minduel.matchmaking.application.TenQuestionSetGenerator.GeneratedQuestionSet;
import com.minduel.matchmaking.application.QuestionCandidate;
import com.minduel.matchmaking.application.QuestionSetAuditTool;
import com.minduel.matchmaking.application.QuestionSetAuditTool.AuditAuthorisation;
import com.minduel.matchmaking.application.QuestionSetAuditTool.AuditReproduction;
import com.minduel.matchmaking.application.port.BattleQuestionSetPort;
import com.minduel.matchmaking.application.port.CompetitionRecommendationPort;
import com.minduel.matchmaking.application.port.CompetitionRecommendationPort.CompetitionOption;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Client and audit projections must not leak raw opponent affinity vectors or private feature
 * material (KB privacy / §12 recommendation and question selection).
 */
final class RecommendationPrivacyTest {
    private static final String[] FORBIDDEN = {
        "rawvector",
        "affinityvector",
        "opponentvector",
        "valuesa",
        "valuesb",
        "confidencea",
        "confidenceb",
        "protectedseed",
        "nationality",
        "ethnicity",
        "exact_location"
    };

    @Test
    void recommendationClientProjectionHasNoRawVectorsOrPrivateFeatures() {
        FakeCatalogue catalogue = new FakeCatalogue();
        for (int i = 0; i < 5; i++) {
            catalogue.options.add(option(UUID.randomUUID(), vec(i)));
        }
        RecommendCompetitionsUseCase useCase = new RecommendCompetitionsUseCase(catalogue);
        UUID a = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UUID b = UUID.fromString("22222222-2222-2222-2222-222222222222");

        // Distinct private vectors for A and B — must not appear in client projection.
        BigDecimal[] privateA = filled(new BigDecimal("0.11"));
        BigDecimal[] privateB = filled(new BigDecimal("-0.22"));

        RecommendResult result = useCase.recommend(
                new RecommendCommand(
                        a, b, "en", privateA, privateB, filled(BigDecimal.ONE), filled(BigDecimal.ONE), true, true),
                new ActorContext(UUID.randomUUID(), Optional.of(a), "127.0.0.1"));

        assertFalse(result.options().isEmpty());
        for (RecommendedCompetition option : result.options()) {
            assertNoForbiddenKeys(option.scoreComponents());
            String blob = option.scoreComponents().toString().toLowerCase();
            assertNoForbiddenBlob(blob);
            assertFalse(blob.contains("0.11"));
            assertFalse(blob.contains("-0.22"));
            // Components may list competitionVersionId and scores only.
            assertTrue(option.competitionVersionId() != null);
        }

        // RecommendedCompetition record has no vector fields.
        assertTrue(
                java.util.Arrays.stream(RecommendedCompetition.class.getRecordComponents())
                        .noneMatch(c -> {
                            String n = c.getName().toLowerCase();
                            return n.contains("vector") || n.contains("confidence");
                        }));
    }

    @Test
    void voteViewNeverExposesOpponentPrivateVoteOrVectors() {
        Clock clock = Clock.fixed(Instant.parse("2026-07-21T12:00:00Z"), ZoneOffset.UTC);
        CompetitionVoteService votes = new CompetitionVoteService(clock);
        UUID matchId = UUID.randomUUID();
        UUID a = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
        UUID b = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
        List<UUID> opts = List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        votes.open(
                new OpenNegotiationCommand(matchId, a, b, opts, UUID.randomUUID()),
                actor(a));
        votes.castVote(new CastVoteCommand(matchId, VoteValue.OPTION_2), actor(a));
        NegotiationView forB = votes.getView(matchId, actor(b));

        assertTrue(forB.opponentHasVoted());
        assertFalse(forB.selfHasVoted());
        String viewBlob = forB.toString().toLowerCase();
        assertFalse(viewBlob.contains("option_2") && viewBlob.contains("opponent"));
        assertTrue(
                java.util.Arrays.stream(NegotiationView.class.getRecordComponents())
                        .noneMatch(c -> {
                            String n = c.getName().toLowerCase();
                            return n.contains("opponentvote")
                                    || n.contains("vector")
                                    || n.contains("private");
                        }));
    }

    @Test
    void questionSetClientAndAuditProjectionHideRawSeedAndOpponentVectors() {
        TenQuestionSetGenerator generator = new TenQuestionSetGenerator(new NoopPersist());
        var centroid = PairCentroidCalculator.compute(
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE));
        List<QuestionCandidate> pool = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            pool.add(new QuestionCandidate(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    "en",
                    true,
                    true,
                    true,
                    true,
                    Set.of(),
                    3,
                    List.of("t"),
                    filled(BigDecimal.ONE),
                    new BigDecimal("0.5")));
        }
        GenerateCommand cmd = new GenerateCommand(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "en",
                pool,
                centroid,
                filled(BigDecimal.ONE),
                Set.of(),
                Set.of(),
                Set.of(),
                3.0d);
        GeneratedQuestionSet full = generator.generate(cmd);
        ClientSafeSet client = full.toClientSafe();

        String clientBlob = client.toString().toLowerCase();
        assertNoForbiddenBlob(clientBlob);
        assertFalse(clientBlob.contains(java.util.HexFormat.of().formatHex(full.protectedSeed())));
        assertTrue(
                java.util.Arrays.stream(ClientSafeSet.class.getRecordComponents())
                        .noneMatch(c -> c.getName().equals("protectedSeed")
                                || c.getName().toLowerCase().contains("vector")));

        QuestionSetAuditTool audit = new QuestionSetAuditTool(generator);
        AuditReproduction reproduction = audit.reproduce(
                new AuditAuthorisation(UUID.randomUUID(), QuestionSetAuditTool.AUDIT_PURPOSE, true),
                QuestionSetAuditTool.seedReferenceFromRaw(full.protectedSeed()),
                cmd);
        ClientSafeSet auditClient = reproduction.clientSafe();
        assertNoForbiddenBlob(auditClient.toString().toLowerCase());
        assertFalse(
                java.util.Arrays.stream(AuditReproduction.class.getRecordComponents())
                        .anyMatch(c -> c.getName().toLowerCase().contains("rawseed")));
    }

    private static void assertNoForbiddenKeys(Map<String, Object> map) {
        flatten(map, "").forEach(key -> {
            String k = key.toLowerCase().replace("_", "");
            for (String f : FORBIDDEN) {
                assertFalse(k.contains(f), "forbidden key material: " + key);
            }
        });
    }

    private static void assertNoForbiddenBlob(String blob) {
        for (String f : FORBIDDEN) {
            assertFalse(blob.contains(f), "forbidden token in projection: " + f);
        }
    }

    private static List<String> flatten(Map<String, Object> map, String prefix) {
        List<String> keys = new ArrayList<>();
        for (Map.Entry<String, Object> e : map.entrySet()) {
            String path = prefix.isEmpty() ? e.getKey() : prefix + "." + e.getKey();
            keys.add(path);
            if (e.getValue() instanceof Map<?, ?> nested) {
                @SuppressWarnings("unchecked")
                Map<String, Object> cast = (Map<String, Object>) nested;
                keys.addAll(flatten(cast, path));
            }
        }
        return keys;
    }

    private static ActorContext actor(UUID id) {
        return new ActorContext(UUID.randomUUID(), Optional.of(id), "127.0.0.1");
    }

    private static CompetitionOption option(UUID id, BigDecimal[] vector) {
        return new CompetitionOption(
                id,
                "en",
                vector,
                new BigDecimal("0.5"),
                new BigDecimal("0.5"),
                AvailabilityBucket.MEDIUM,
                BigDecimal.ZERO,
                false,
                false,
                12);
    }

    private static BigDecimal[] filled(BigDecimal v) {
        BigDecimal[] a = new BigDecimal[32];
        Arrays.fill(a, v);
        return a;
    }

    private static BigDecimal[] vec(int seed) {
        BigDecimal[] a = filled(BigDecimal.ZERO);
        a[seed % 32] = BigDecimal.ONE;
        return a;
    }

    private static final class FakeCatalogue implements CompetitionRecommendationPort {
        final List<CompetitionOption> options = new ArrayList<>();

        @Override
        public List<CompetitionOption> listRecommendable(
                String language, UUID pairAccountA, UUID pairAccountB) {
            return List.copyOf(options);
        }

        @Override
        public Optional<CompetitionOption> approvedNeutralFallback(String language) {
            return Optional.empty();
        }
    }

    private static final class NoopPersist implements BattleQuestionSetPort {
        @Override
        public void persistTenQuestionSet(
                UUID battleId,
                UUID competitionVersionId,
                List<UUID> questionVersionIds,
                String formulaVersion,
                String seedFingerprint) {}
    }
}
