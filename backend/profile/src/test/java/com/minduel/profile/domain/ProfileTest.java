package com.minduel.profile.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class ProfileTest {
    private static final Instant NOW = Instant.parse("2026-07-23T15:00:00Z");

    @Test
    void separatesPublicAliasAvatarFromOptionalPrivateFieldsAndSettings() {
        UUID accountId = UUID.randomUUID();
        UUID avatarId = UUID.randomUUID();
        Alias alias = Alias.of("Public Falcon");
        Profile profile = Profile.create(accountId, alias, avatarId, "en", NOW);

        assertEquals(alias, profile.publicIdentity().alias());
        assertEquals(avatarId, profile.publicIdentity().avatarId());
        assertTrue(profile.privateFields().bio().isEmpty());
        assertTrue(profile.privateFields().countryBand().isEmpty());
        // Privacy by default: field settings hidden and matching off.
        assertFalse(profile.settingFor(Profile.FIELD_COUNTRY_BAND).visible());
        assertFalse(profile.settingFor(Profile.FIELD_AFFINITY_VECTOR).matchingEnabled());
        assertEquals("en", profile.language());
        assertEquals(0, profile.version());
    }

    @Test
    void fromParticipantMapsRowSettingsAndBoundaries() {
        UUID accountId = UUID.randomUUID();
        UUID avatarId = UUID.randomUUID();
        ParticipantProfile row = new ParticipantProfile(
                accountId,
                "Curious Player",
                "curious player",
                avatarId,
                Optional.of("Hello"),
                Optional.of("EU"),
                Optional.of("TERTIARY"),
                "ar",
                3,
                NOW.minusSeconds(100),
                NOW);
        List<ProfileSetting> settings = List.of(
                new ProfileSetting(UUID.randomUUID(), accountId, Profile.FIELD_COUNTRY_BAND, true, false, NOW),
                new ProfileSetting(UUID.randomUUID(), accountId, Profile.FIELD_AFFINITY_VECTOR, false, true, NOW));
        List<ContentBoundary> boundaries = List.of(
                new ContentBoundary(UUID.randomUUID(), accountId, "POLITICS", true, NOW),
                new ContentBoundary(UUID.randomUUID(), accountId, "GAMBLING", false, NOW));

        Profile profile = Profile.fromParticipant(row, settings, boundaries);
        assertEquals("Curious Player", profile.alias().display());
        assertEquals(Optional.of("Hello"), profile.privateFields().bio());
        assertTrue(profile.settingFor(Profile.FIELD_COUNTRY_BAND).visible());
        assertTrue(profile.settingFor(Profile.FIELD_AFFINITY_VECTOR).matchingEnabled());
        assertEquals(List.of("POLITICS"), profile.excludedContentBoundaries());
        assertEquals(3, profile.version());
        assertEquals("ar", profile.language());
    }
}
