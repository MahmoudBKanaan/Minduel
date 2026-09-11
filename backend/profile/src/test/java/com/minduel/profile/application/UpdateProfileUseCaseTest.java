package com.minduel.profile.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.profile.application.port.AliasCryptoPort;
import com.minduel.profile.application.port.ProfileAuditPort;
import com.minduel.profile.application.port.ProfileIdempotencyPort;
import com.minduel.profile.domain.AliasHistory;
import com.minduel.profile.domain.AliasHistoryRepository;
import com.minduel.profile.domain.Avatar;
import com.minduel.profile.domain.AvatarRepository;
import com.minduel.profile.domain.ContentBoundary;
import com.minduel.profile.domain.ContentBoundaryRepository;
import com.minduel.profile.domain.ParticipantProfile;
import com.minduel.profile.domain.ParticipantProfileRepository;
import com.minduel.profile.domain.ProfileSetting;
import com.minduel.profile.domain.ProfileSettingRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class UpdateProfileUseCaseTest {
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c80");
    private static final Instant NOW = Instant.parse("2026-07-23T18:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryProfiles profiles;
    private InMemorySettings settings;
    private InMemoryBoundaries boundaries;
    private InMemoryAliasHistory history;
    private RecordingAudit audit;
    private InMemoryIdempotency idempotency;
    private UpdateProfileUseCase useCase;
    private UUID accountId;
    private UUID avatarId;

    @BeforeEach
    void setUp() {
        profiles = new InMemoryProfiles();
        settings = new InMemorySettings();
        boundaries = new InMemoryBoundaries();
        history = new InMemoryAliasHistory();
        audit = new RecordingAudit();
        idempotency = new InMemoryIdempotency();
        accountId = UUID.randomUUID();
        avatarId = UUID.randomUUID();
        profiles.create(new ParticipantProfile(
                accountId,
                "MindfulFalcon",
                "mindfulfalcon",
                avatarId,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                "en",
                0,
                NOW.minusSeconds(100),
                NOW.minusSeconds(100)));
        GetOwnProfileUseCase getOwn = new GetOwnProfileUseCase(profiles, settings, boundaries);
        useCase = new UpdateProfileUseCase(
                profiles,
                settings,
                boundaries,
                new EmptyAvatars(),
                history,
                new PlainAliasCrypto(),
                audit,
                idempotency,
                getOwn,
                CLOCK);
    }

    @Test
    void requiresAuthenticatedOwner() {
        ActorContext actor = new ActorContext(CORRELATION_ID, Optional.empty(), "127.0.0.1");
        assertThrows(AuthenticationFailureException.class, () -> useCase.update(validCommand(), actor));
    }

    @Test
    void requiresAtLeastOneExplicitField() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new PatchProfileCommand(
                        null, null, null, null, null, null, null, null, null, "patch-profile-key-01"));
    }

    @Test
    void appliesExplicitPatchWithOptimisticVersionBumpAndAudit() {
        PatchProfileResult result = useCase.update(
                new PatchProfileCommand(
                        null,
                        null,
                        "Hello bio",
                        "EU",
                        null,
                        null,
                        new PatchProfileCommand.Visibility(true, false, false, true),
                        null,
                        null,
                        "patch-profile-key-02"),
                authenticatedActor());
        assertTrue(result.version() >= 1);
        assertEquals("Hello bio", result.profile().optionalFields().selfDescription());
        assertEquals("EU", result.profile().optionalFields().countryBand());
        assertTrue(result.profile().visibilitySettings().countryBand());
        assertTrue(audit.actions.contains("profile.patch"));
        assertEquals(
                "Hello bio",
                profiles.findByAccountId(accountId).orElseThrow().bio().orElseThrow());
    }

    @Test
    void aliasChangeRecordsHistoryRespectsCooldownAndAudits() {
        PatchProfileResult first = useCase.update(
                new PatchProfileCommand(
                        "NewAliasOne", null, null, null, null, null, null, null, null, "patch-alias-key-01"),
                authenticatedActor());
        assertEquals("NewAliasOne", first.profile().alias());
        assertEquals(1, history.rows.size());
        assertTrue(audit.actions.contains("profile.alias.change"));

        useCase.update(
                new PatchProfileCommand(
                        "NewAliasTwo", null, null, null, null, null, null, null, null, "patch-alias-key-02"),
                authenticatedActor());
        useCase.update(
                new PatchProfileCommand(
                        "NewAliasThree", null, null, null, null, null, null, null, null, "patch-alias-key-03"),
                authenticatedActor());
        assertEquals(3, history.rows.size());
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.update(
                        new PatchProfileCommand(
                                "NewAliasFour", null, null, null, null, null, null, null, null, "patch-alias-key-04"),
                        authenticatedActor()));
    }

    @Test
    void optimisticConflictWhenVersionStale() {
        ParticipantProfile stale = profiles.findByAccountId(accountId).orElseThrow();
        profiles.forceVersion(accountId, stale.version() + 5);
        // Load still has old version in use case... useCase loads fresh so we need concurrent style:
        profiles.staleOnUpdate = true;
        assertThrows(
                StateConflictException.class,
                () -> useCase.update(
                        new PatchProfileCommand(
                                null, null, "x", null, null, null, null, null, null, "patch-stale-key-01"),
                        authenticatedActor()));
    }

    @Test
    void idempotentReplayReturnsSameResult() {
        PatchProfileCommand command = validCommand();
        PatchProfileResult a = useCase.update(command, authenticatedActor());
        PatchProfileResult b = useCase.update(command, authenticatedActor());
        assertEquals(a.version(), b.version());
        assertEquals(a.profile().alias(), b.profile().alias());
    }

    @Test
    void rejectsAvatarThatIsNotInTheActiveCatalogue() {
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.update(
                        new PatchProfileCommand(
                                null,
                                UUID.randomUUID(),
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                "patch-avatar-key-01"),
                        authenticatedActor()));
    }

    private PatchProfileCommand validCommand() {
        return new PatchProfileCommand(
                "MindfulFalcon", null, null, null, null, null, null, null, null, "patch-profile-key-01");
    }

    private ActorContext authenticatedActor() {
        return new ActorContext(CORRELATION_ID, Optional.of(accountId), "127.0.0.1");
    }

    static final class InMemoryProfiles implements ParticipantProfileRepository {
        final Map<UUID, ParticipantProfile> byAccount = new ConcurrentHashMap<>();
        boolean staleOnUpdate;

        void forceVersion(UUID accountId, long version) {
            ParticipantProfile p = byAccount.get(accountId);
            byAccount.put(
                    accountId,
                    new ParticipantProfile(
                            p.accountId(),
                            p.alias(),
                            p.aliasCanonical(),
                            p.avatarId(),
                            p.bio(),
                            p.countryBand(),
                            p.educationBand(),
                            p.language(),
                            version,
                            p.createdAt(),
                            p.updatedAt()));
        }

        @Override
        public ParticipantProfile create(ParticipantProfile profile) {
            byAccount.put(profile.accountId(), profile);
            return profile;
        }

        @Override
        public ParticipantProfile update(ParticipantProfile profile) {
            ParticipantProfile current = byAccount.get(profile.accountId());
            if (current == null || current.version() != profile.version() || staleOnUpdate) {
                throw new org.springframework.dao.OptimisticLockingFailureException("stale");
            }
            ParticipantProfile next = new ParticipantProfile(
                    profile.accountId(),
                    profile.alias(),
                    profile.aliasCanonical(),
                    profile.avatarId(),
                    profile.bio(),
                    profile.countryBand(),
                    profile.educationBand(),
                    profile.language(),
                    current.version() + 1,
                    profile.createdAt(),
                    profile.updatedAt());
            byAccount.put(profile.accountId(), next);
            return next;
        }

        @Override
        public Optional<ParticipantProfile> findByAccountId(UUID accountId) {
            return Optional.ofNullable(byAccount.get(accountId));
        }

        @Override
        public Optional<ParticipantProfile> findByCanonicalAlias(String aliasCanonical) {
            return byAccount.values().stream()
                    .filter(p -> p.aliasCanonical().equals(aliasCanonical))
                    .findFirst();
        }
    }

    static final class InMemorySettings implements ProfileSettingRepository {
        final Map<String, ProfileSetting> byKey = new ConcurrentHashMap<>();

        @Override
        public ProfileSetting create(ProfileSetting setting) {
            byKey.put(setting.accountId() + ":" + setting.fieldName(), setting);
            return setting;
        }

        @Override
        public Optional<ProfileSetting> findByAccountAndField(UUID accountId, String fieldName) {
            return Optional.ofNullable(byKey.get(accountId + ":" + fieldName));
        }

        @Override
        public List<ProfileSetting> findByAccount(UUID accountId) {
            return byKey.values().stream()
                    .filter(s -> s.accountId().equals(accountId))
                    .toList();
        }

        @Override
        public boolean updateControls(ProfileSetting expectedCurrent, boolean visible, boolean matchingEnabled) {
            ProfileSetting next = new ProfileSetting(
                    expectedCurrent.id(),
                    expectedCurrent.accountId(),
                    expectedCurrent.fieldName(),
                    visible,
                    matchingEnabled,
                    expectedCurrent.updatedAt().plusSeconds(1));
            byKey.put(expectedCurrent.accountId() + ":" + expectedCurrent.fieldName(), next);
            return true;
        }
    }

    static final class InMemoryBoundaries implements ContentBoundaryRepository {
        final List<ContentBoundary> rows = new ArrayList<>();

        @Override
        public ContentBoundary create(ContentBoundary boundary) {
            rows.add(boundary);
            return boundary;
        }

        @Override
        public Optional<ContentBoundary> findByAccountAndCode(UUID accountId, String boundaryCode) {
            return rows.stream()
                    .filter(b ->
                            b.accountId().equals(accountId) && b.boundaryCode().equals(boundaryCode))
                    .findFirst();
        }

        @Override
        public List<ContentBoundary> findExcludedByAccount(UUID accountId) {
            return rows.stream()
                    .filter(b -> b.accountId().equals(accountId) && b.excluded())
                    .toList();
        }

        @Override
        public boolean updateExclusion(ContentBoundary expectedCurrent, boolean excluded) {
            return true;
        }
    }

    static final class InMemoryAliasHistory implements AliasHistoryRepository {
        final List<AliasHistory> rows = new ArrayList<>();

        @Override
        public AliasHistory append(AliasHistory history) {
            rows.add(history);
            return history;
        }

        @Override
        public List<AliasHistory> findRecentByAccount(UUID accountId) {
            return rows.stream().filter(h -> h.accountId().equals(accountId)).toList();
        }
    }

    static final class EmptyAvatars implements AvatarRepository {
        @Override
        public Avatar createDraft(Avatar avatar) {
            return avatar;
        }

        @Override
        public Optional<Avatar> findByIdAndVersion(UUID avatarId, int version) {
            return Optional.empty();
        }

        @Override
        public List<Avatar> findActive() {
            return List.of();
        }

        @Override
        public boolean activate(UUID avatarId, int version) {
            return false;
        }

        @Override
        public boolean retire(UUID avatarId, int version) {
            return false;
        }
    }

    static final class PlainAliasCrypto implements AliasCryptoPort {
        @Override
        public byte[] encryptAlias(String displayAlias) {
            return displayAlias.getBytes(StandardCharsets.UTF_8);
        }

        @Override
        public byte[] lookupHash(String canonicalAlias) {
            return ("h:" + canonicalAlias).getBytes(StandardCharsets.UTF_8);
        }
    }

    static final class RecordingAudit implements ProfileAuditPort {
        final List<String> actions = new ArrayList<>();

        @Override
        public void record(
                UUID correlationId,
                UUID actorAccountId,
                String action,
                String resourceType,
                String resourceId,
                Map<String, String> attributes) {
            actions.add(action);
        }
    }

    static final class InMemoryIdempotency implements ProfileIdempotencyPort {
        final Map<String, Object> store = new ConcurrentHashMap<>();

        @Override
        public <T> Optional<T> find(UUID accountId, String operation, String idempotencyKey, Class<T> type) {
            Object value = store.get(accountId + ":" + operation + ":" + idempotencyKey);
            return type.isInstance(value) ? Optional.of(type.cast(value)) : Optional.empty();
        }

        @Override
        public void store(UUID accountId, String operation, String idempotencyKey, Object result) {
            store.put(accountId + ":" + operation + ":" + idempotencyKey, result);
        }
    }
}
