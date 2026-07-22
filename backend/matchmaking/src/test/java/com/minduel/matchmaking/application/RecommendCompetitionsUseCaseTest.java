package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.CompetitionScoreCalculator.AvailabilityBucket;
import com.minduel.matchmaking.application.RecommendCompetitionsUseCase.RecommendCommand;
import com.minduel.matchmaking.application.RecommendCompetitionsUseCase.RecommendResult;
import com.minduel.matchmaking.application.port.CompetitionRecommendationPort;
import com.minduel.matchmaking.application.port.CompetitionRecommendationPort.CompetitionOption;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class RecommendCompetitionsUseCaseTest {
    private FakeCatalogue catalogue;
    private RecommendCompetitionsUseCase useCase;
    private UUID accountA;
    private UUID accountB;

    @BeforeEach
    void setUp() {
        catalogue = new FakeCatalogue();
        useCase = new RecommendCompetitionsUseCase(catalogue);
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
    }

    @Test
    void returnsFourDiverseOptionsWhenAvailable() {
        for (int i = 0; i < 6; i++) {
            catalogue.options.add(option(UUID.randomUUID(), vec(i), false, false));
        }
        RecommendResult result = useCase.recommend(command(), actor(accountA));
        assertEquals(4, result.options().size());
        assertFalse(result.usedNeutralFallback());
        assertEquals(6, result.eligibleCandidateCount());
        assertTrue(result.options().stream().noneMatch(o -> o.neutralFallback()));
    }

    @Test
    void returnsSafeAvailablePlusNeutralFallbackWhenFewerThanFour() {
        catalogue.options.add(option(UUID.randomUUID(), vec(0), false, false));
        catalogue.options.add(option(UUID.randomUUID(), vec(1), false, false));
        UUID neutralId = UUID.randomUUID();
        catalogue.neutral = Optional.of(option(neutralId, vec(2), false, false));

        RecommendResult result = useCase.recommend(command(), actor(accountA));
        assertEquals(3, result.options().size());
        assertTrue(result.usedNeutralFallback());
        assertTrue(result.options().stream().anyMatch(o -> o.neutralFallback()));
        assertTrue(result.options().stream()
                .anyMatch(o -> o.competitionVersionId().equals(neutralId)));
    }

    @Test
    void hardSafetyExclusionsNeverRecommended() {
        UUID safe = UUID.randomUUID();
        UUID unsafe = UUID.randomUUID();
        catalogue.options.add(option(safe, vec(0), false, false));
        catalogue.options.add(option(unsafe, vec(1), false, true));
        catalogue.neutral = Optional.of(option(UUID.randomUUID(), vec(2), false, false));

        RecommendResult result = useCase.recommend(command(), actor(accountA));
        assertTrue(result.options().stream()
                .noneMatch(o -> o.competitionVersionId().equals(unsafe)));
        assertTrue(result.options().stream()
                .anyMatch(o -> o.competitionVersionId().equals(safe)));
    }

    @Test
    void requiresAuthenticatedPairParticipant() {
        catalogue.options.add(option(UUID.randomUUID(), vec(0), false, false));
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.recommend(
                        command(),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "x")));
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.recommend(command(), actor(UUID.randomUUID())));
    }

    private RecommendCommand command() {
        return new RecommendCommand(
                accountA,
                accountB,
                "en",
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                true,
                true);
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }

    private static CompetitionOption option(
            UUID id, BigDecimal[] vector, boolean boundary, boolean safety) {
        return new CompetitionOption(
                id,
                "en",
                vector,
                new BigDecimal("0.5"),
                new BigDecimal("0.5"),
                AvailabilityBucket.MEDIUM,
                BigDecimal.ZERO,
                boundary,
                safety,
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
        a[(seed + 3) % 32] = new BigDecimal("0.5");
        return a;
    }

    private static final class FakeCatalogue implements CompetitionRecommendationPort {
        final List<CompetitionOption> options = new ArrayList<>();
        Optional<CompetitionOption> neutral = Optional.empty();

        @Override
        public List<CompetitionOption> listRecommendable(
                String language, UUID pairAccountA, UUID pairAccountB) {
            return List.copyOf(options);
        }

        @Override
        public Optional<CompetitionOption> approvedNeutralFallback(String language) {
            return neutral;
        }
    }
}
