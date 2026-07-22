package com.minduel.profile.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.profile.domain.ContentBoundary;
import com.minduel.profile.domain.ContentBoundaryRepository;
import com.minduel.profile.domain.ParticipantProfile;
import com.minduel.profile.domain.ParticipantProfileRepository;
import com.minduel.profile.domain.Profile;
import com.minduel.profile.domain.ProfileSetting;
import com.minduel.profile.domain.ProfileSettingRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class GetOwnProfileUseCaseTest {
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c70");
    private static final Instant NOW = Instant.parse("2026-07-23T17:00:00Z");

    private InMemoryProfiles profiles;
    private InMemorySettings settings;
    private InMemoryBoundaries boundaries;
    private GetOwnProfileUseCase useCase;
    private UUID accountId;
    private UUID avatarId;

    @BeforeEach
    void setUp() {
        profiles = new InMemoryProfiles();
        settings = new InMemorySettings();
        boundaries = new InMemoryBoundaries();
        useCase = new GetOwnProfileUseCase(profiles, settings, boundaries);
        accountId = UUID.randomUUID();
        avatarId = UUID.randomUUID();
        profiles.create(new ParticipantProfile(
                accountId,
                "Mindful Falcon",
                "mindful falcon",
                avatarId,
                Optional.of("Bio text"),
                Optional.of("EU"),
                Optional.of("TERTIARY"),
                "en",
                1,
                NOW.minusSeconds(60),
                NOW));
        settings.create(new ProfileSetting(UUID.randomUUID(), accountId, Profile.FIELD_COUNTRY_BAND, true, false, NOW));
        settings.create(
                new ProfileSetting(UUID.randomUUID(), accountId, Profile.FIELD_AFFINITY_VECTOR, false, true, NOW));
        boundaries.create(new ContentBoundary(UUID.randomUUID(), accountId, "POLITICS", true, NOW));
    }

    @Test
    void requiresAuthenticatedOwner() {
        ActorContext actor = new ActorContext(CORRELATION_ID, Optional.empty(), "127.0.0.1");
        assertThrows(AuthenticationFailureException.class, () -> useCase.get(new GetProfileQuery(), actor));
    }

    @Test
    void returnsOwnEditableProfileAndControls() {
        GetProfileResult result = useCase.get(new GetProfileQuery(), authenticatedActor());
        assertEquals("Mindful Falcon", result.alias());
        assertEquals(avatarId, result.avatarId());
        assertEquals("EU", result.optionalFields().countryBand());
        assertEquals("Bio text", result.optionalFields().selfDescription());
        assertTrue(result.visibilitySettings().countryBand());
        assertFalse(result.visibilitySettings().education());
        assertTrue(result.matchingSettings().affinityVector());
        assertEquals(GetProfileResult.Language.en, result.language());
        assertTrue(result.contentBoundaries().contains(GetProfileResult.ContentBoundary.POLITICS));
    }

    @Test
    void rejectsMissingProfileForOwner() {
        ActorContext other = new ActorContext(CORRELATION_ID, Optional.of(UUID.randomUUID()), "127.0.0.1");
        assertThrows(ObjectForbiddenException.class, () -> useCase.get(new GetProfileQuery(), other));
    }

    private ActorContext authenticatedActor() {
        return new ActorContext(CORRELATION_ID, Optional.of(accountId), "127.0.0.1");
    }

    static final class InMemoryProfiles implements ParticipantProfileRepository {
        final Map<UUID, ParticipantProfile> byAccount = new ConcurrentHashMap<>();

        @Override
        public ParticipantProfile create(ParticipantProfile profile) {
            byAccount.put(profile.accountId(), profile);
            return profile;
        }

        @Override
        public ParticipantProfile update(ParticipantProfile profile) {
            byAccount.put(profile.accountId(), profile);
            return profile;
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
        final List<ProfileSetting> rows = new ArrayList<>();

        @Override
        public ProfileSetting create(ProfileSetting setting) {
            rows.add(setting);
            return setting;
        }

        @Override
        public Optional<ProfileSetting> findByAccountAndField(UUID accountId, String fieldName) {
            return rows.stream()
                    .filter(s ->
                            s.accountId().equals(accountId) && s.fieldName().equals(fieldName))
                    .findFirst();
        }

        @Override
        public List<ProfileSetting> findByAccount(UUID accountId) {
            return rows.stream().filter(s -> s.accountId().equals(accountId)).toList();
        }

        @Override
        public boolean updateControls(ProfileSetting expectedCurrent, boolean visible, boolean matchingEnabled) {
            return false;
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
            return false;
        }
    }
}
