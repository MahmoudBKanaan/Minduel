package com.minduel.safety.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.safety.domain.Appeal;
import com.minduel.safety.domain.AppealRepository;
import com.minduel.safety.domain.ModerationAction;
import com.minduel.safety.domain.ModerationAction.Type;
import com.minduel.safety.domain.ModerationActionRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("1379 SubmitAppealUseCase")
final class SubmitAppealUseCaseTest {
    private static final Instant T0 = Instant.parse("2026-07-27T21:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryAppeals appeals;
    private InMemoryActions actions;
    private SubmitAppealUseCase useCase;
    private UUID appellant;
    private UUID actionId;

    @BeforeEach
    void setUp() {
        appeals = new InMemoryAppeals();
        actions = new InMemoryActions();
        useCase = new SubmitAppealUseCase(
                appeals,
                actions,
                SensitiveNoteCipher.memoryXorStub(new byte[] {9, 1, 4}),
                CLOCK,
                Duration.ofDays(14));
        appellant = UUID.randomUUID();
        ModerationAction action = ModerationAction.issue(
                UUID.randomUUID(),
                UUID.randomUUID(),
                appellant,
                Type.SUSPENSION,
                "HARASSMENT",
                T0.minus(Duration.ofDays(1)),
                T0.plus(Duration.ofDays(6)),
                UUID.randomUUID(),
                T0.minus(Duration.ofDays(1)));
        actions.record(action);
        actionId = action.id();
    }

    @Test
    void submitsEncryptedAppealForEligibleAction() {
        CreateAppealResult result = useCase.create(
                new CreateAppealCommand(actionId, "I disagree with this sanction.", "create-appeal-key-01"),
                actor(appellant));

        assertEquals(CreateAppealResult.Status.SUBMITTED, result.status());
        assertNotNull(result.appealId());
        Appeal stored = appeals.findById(result.appealId()).orElseThrow();
        assertEquals(appellant, stored.appellantAccountId());
        assertEquals("SUBMITTED", stored.state());
        assertTrue(stored.statementCiphertext().length > 0);
        assertTrue(new String(stored.statementCiphertext()).indexOf("disagree") < 0
                || stored.statementCiphertext()[0] != (byte) 'I');
    }

    @Test
    void rejectsWrongAppellantPastDeadlineAndDuplicate() {
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.create(
                        new CreateAppealCommand(actionId, "statement text here", "create-appeal-key-02"),
                        actor(UUID.randomUUID())));

        // past deadline
        SubmitAppealUseCase expiredWindow = new SubmitAppealUseCase(
                appeals,
                actions,
                SensitiveNoteCipher.memoryXorStub(new byte[] {1}),
                Clock.fixed(T0.plus(Duration.ofDays(20)), ZoneOffset.UTC),
                Duration.ofDays(14));
        assertThrows(
                StateConflictException.class,
                () -> expiredWindow.create(
                        new CreateAppealCommand(actionId, "too late for appeal!", "create-appeal-key-03"),
                        actor(appellant)));

        useCase.create(
                new CreateAppealCommand(actionId, "first appeal statement", "create-appeal-key-04"),
                actor(appellant));
        assertThrows(
                StateConflictException.class,
                () -> useCase.create(
                        new CreateAppealCommand(actionId, "second appeal attempt", "create-appeal-key-05"),
                        actor(appellant)));
    }

    @Test
    void informationActionIsNotAppealable() {
        ModerationAction info = ModerationAction.issue(
                UUID.randomUUID(),
                UUID.randomUUID(),
                appellant,
                Type.INFORMATION,
                "SPAM",
                T0,
                null,
                UUID.randomUUID(),
                T0);
        actions.record(info);
        assertThrows(
                StateConflictException.class,
                () -> useCase.create(
                        new CreateAppealCommand(
                                info.id(), "cannot appeal information", "create-appeal-key-06"),
                        actor(appellant)));
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "test");
    }

    private static final class InMemoryAppeals implements AppealRepository {
        private final Map<UUID, Appeal> byId = new ConcurrentHashMap<>();

        @Override
        public Appeal submit(Appeal appeal) {
            byId.put(appeal.id(), appeal);
            return appeal;
        }

        @Override
        public Optional<Appeal> findById(UUID id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public List<Appeal> findActionAppeals(UUID moderationActionId) {
            return byId.values().stream()
                    .filter(a -> a.moderationActionId().equals(moderationActionId))
                    .toList();
        }

        @Override
        public List<Appeal> findAppellantAppeals(UUID appellantAccountId) {
            return List.of();
        }

        @Override
        public List<Appeal> findReviewQueue(String state) {
            return List.of();
        }

        @Override
        public boolean decide(
                UUID appealId,
                String expectedState,
                String nextState,
                UUID reviewerId,
                Instant decidedAt,
                String decision) {
            return false;
        }
    }

    private static final class InMemoryActions implements ModerationActionRepository {
        private final Map<UUID, ModerationAction> byId = new ConcurrentHashMap<>();

        @Override
        public ModerationAction record(ModerationAction action) {
            byId.put(action.id(), action);
            return action;
        }

        @Override
        public Optional<ModerationAction> findById(UUID id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public List<ModerationAction> findCaseActions(UUID caseId) {
            return List.of();
        }

        @Override
        public List<ModerationAction> findTargetActions(UUID targetAccountId) {
            return List.of();
        }

        @Override
        public List<ModerationAction> findEffectiveActions(UUID targetAccountId, Instant at) {
            return List.of();
        }
    }
}
