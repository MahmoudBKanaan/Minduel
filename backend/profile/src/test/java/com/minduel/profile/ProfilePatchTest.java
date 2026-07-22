package com.minduel.profile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.profile.application.ActorContext;
import com.minduel.profile.application.GetOwnProfileUseCase;
import com.minduel.profile.application.PatchProfileCommand;
import com.minduel.profile.application.PatchProfileResult;
import com.minduel.profile.application.StateConflictException;
import com.minduel.profile.application.UpdateProfileUseCase;
import com.minduel.profile.application.port.AliasCryptoPort;
import com.minduel.profile.application.port.ProfileIdempotencyPort;
import com.minduel.profile.domain.AliasHistory;
import com.minduel.profile.domain.AliasHistoryRepository;
import com.minduel.profile.domain.Avatar;
import com.minduel.profile.domain.AvatarRepository;
import com.minduel.profile.domain.ContentBoundary;
import com.minduel.profile.domain.ContentBoundaryRepository;
import com.minduel.profile.domain.ParticipantProfile;
import com.minduel.profile.domain.ParticipantProfileRepository;
import com.minduel.profile.domain.Profile;
import com.minduel.profile.domain.ProfileSetting;
import com.minduel.profile.domain.ProfileSettingRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * Profile patch: explicit fields only, optimistic lock, and visibility vs matching-use separation
 * (KB FR-005).
 */
final class ProfilePatchTest {
    private static final UUID CORRELATION = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81d01");
    private static final Instant NOW = Instant.parse("2026-07-24T14:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryProfiles profiles;
    private InMemorySettings settings;
    private InMemoryBoundaries boundaries;
    private UpdateProfileUseCase useCase;
    private UUID accountId;
    private UUID avatarId;
    private ActorContext actor;

    @BeforeEach
    void setUp() {
        profiles = new InMemoryProfiles();
        settings = new InMemorySettings();
        boundaries = new InMemoryBoundaries();
        accountId = UUID.randomUUID();
        avatarId = UUID.randomUUID();
        actor = new ActorContext(CORRELATION, Optional.of(accountId), "203.0.113.10");
        profiles.create(new ParticipantProfile(
                accountId,
                "PatchPlayer",
                "patchplayer",
                avatarId,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                "en",
                0,
                NOW.minusSeconds(60),
                NOW.minusSeconds(60)));
        GetOwnProfileUseCase getOwn = new GetOwnProfileUseCase(profiles, settings, boundaries);
        useCase = new UpdateProfileUseCase(
                profiles,
                settings,
                boundaries,
                new EmptyAvatars(),
                new InMemoryAliasHistory(),
                new PlainCrypto(),
                (c, a, action, rt, rid, attrs) -> {},
                new InMemoryIdempotency(),
                getOwn,
                CLOCK);
    }

    @Test
    void appliesOnlyExplicitPatchFields() {
        PatchProfileResult result = useCase.update(
                new PatchProfileCommand(
                        null,
                        null,
                        "Bio only",
                        "EU",
                        null,
                        null,
                        null,
                        null,
                        null,
                        "patch-explicit-fields-01"),
                actor);

        assertEquals("PatchPlayer", result.profile().alias());
        assertEquals(avatarId, result.profile().avatarId());
        assertEquals("Bio only", result.profile().optionalFields().selfDescription());
        assertEquals("EU", result.profile().optionalFields().countryBand());
        assertEquals(null, result.profile().optionalFields().education());
        assertTrue(result.version() >= 1);
    }

    @Test
    void optimisticLockRejectsStaleVersion() {
        profiles.failNextUpdateWithStaleVersion = true;
        assertThrows(
                StateConflictException.class,
                () -> useCase.update(
                        new PatchProfileCommand(
                                null, null, "x", null, null, null, null, null, null, "patch-optimistic-01"),
                        actor));
    }

    @Test
    void visibilityAndMatchingUseRemainSeparateControls() {
        useCase.update(
                new PatchProfileCommand(
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        new PatchProfileCommand.Visibility(true, false, true, false),
                        new PatchProfileCommand.MatchingUse(true, false),
                        null,
                        "patch-visibility-match-01"),
                actor);

        assertTrue(settings.findByAccountAndField(accountId, Profile.FIELD_COUNTRY_BAND)
                .orElseThrow()
                .visible());
        assertFalse(settings.findByAccountAndField(accountId, Profile.FIELD_COUNTRY_BAND)
                .orElseThrow()
                .matchingEnabled());

        assertTrue(settings.findByAccountAndField(accountId, Profile.FIELD_AFFINITY_VECTOR)
                .orElseThrow()
                .matchingEnabled());
        assertFalse(settings.findByAccountAndField(accountId, Profile.FIELD_AFFINITY_VECTOR)
                .orElseThrow()
                .visible());

        // Interests: visibility true from visibility patch; matching left false unless set.
        ProfileSetting interests = settings.findByAccountAndField(accountId, Profile.FIELD_INTERESTS).orElseThrow();
        assertTrue(interests.visible());
        assertFalse(interests.matchingEnabled());

        // Second patch turns interest matching on without forcing affinity visibility.
        useCase.update(
                new PatchProfileCommand(
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        new PatchProfileCommand.MatchingUse(null, true),
                        null,
                        "patch-visibility-match-02"),
                actor);
        ProfileSetting interestsAfter =
                settings.findByAccountAndField(accountId, Profile.FIELD_INTERESTS).orElseThrow();
        assertTrue(interestsAfter.visible());
        assertTrue(interestsAfter.matchingEnabled());
        assertFalse(settings.findByAccountAndField(accountId, Profile.FIELD_AFFINITY_VECTOR)
                .orElseThrow()
                .visible());
    }

    @Test
    void requiresAtLeastOneExplicitField() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new PatchProfileCommand(
                        null, null, null, null, null, null, null, null, null, "patch-empty-key-01"));
    }

    static final class InMemoryProfiles implements ParticipantProfileRepository {
        final Map<UUID, ParticipantProfile> byAccount = new ConcurrentHashMap<>();
        boolean failNextUpdateWithStaleVersion;

        @Override
        public ParticipantProfile create(ParticipantProfile profile) {
            byAccount.put(profile.accountId(), profile);
            return profile;
        }

        @Override
        public ParticipantProfile update(ParticipantProfile profile) {
            ParticipantProfile current = byAccount.get(profile.accountId());
            if (current == null || current.version() != profile.version() || failNextUpdateWithStaleVersion) {
                throw new OptimisticLockingFailureException("stale");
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
            return byKey.values().stream().filter(s -> s.accountId().equals(accountId)).toList();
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
        @Override
        public ContentBoundary create(ContentBoundary boundary) {
            return boundary;
        }

        @Override
        public Optional<ContentBoundary> findByAccountAndCode(UUID accountId, String boundaryCode) {
            return Optional.empty();
        }

        @Override
        public List<ContentBoundary> findExcludedByAccount(UUID accountId) {
            return List.of();
        }

        @Override
        public boolean updateExclusion(ContentBoundary expectedCurrent, boolean excluded) {
            return true;
        }
    }

    static final class InMemoryAliasHistory implements AliasHistoryRepository {
        @Override
        public AliasHistory append(AliasHistory history) {
            return history;
        }

        @Override
        public List<AliasHistory> findRecentByAccount(UUID accountId) {
            return List.of();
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

    static final class PlainCrypto implements AliasCryptoPort {
        @Override
        public byte[] encryptAlias(String displayAlias) {
            return displayAlias.getBytes(StandardCharsets.UTF_8);
        }

        @Override
        public byte[] lookupHash(String canonicalAlias) {
            return ("h:" + canonicalAlias).getBytes(StandardCharsets.UTF_8);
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
