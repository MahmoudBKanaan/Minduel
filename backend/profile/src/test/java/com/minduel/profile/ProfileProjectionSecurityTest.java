package com.minduel.profile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.profile.application.OpponentProfileProjection;
import com.minduel.profile.application.OpponentProfileProjection.OpponentView;
import com.minduel.profile.domain.Alias;
import com.minduel.profile.domain.ParticipantProfile;
import com.minduel.profile.domain.Profile;
import com.minduel.profile.domain.ProfileSetting;
import java.lang.reflect.RecordComponent;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * Opponent-facing profile projection security (KB D-002 / privacy): never email, provider ID,
 * optional fields the owner hid, or affinity vector material.
 */
final class ProfileProjectionSecurityTest {
    private static final Instant NOW = Instant.parse("2026-07-24T16:00:00Z");
    private static final Set<String> FORBIDDEN_COMPONENT_NAMES = Set.of(
            "email",
            "emailAddress",
            "providerId",
            "providerSubject",
            "provider",
            "affinityVector",
            "vector",
            "rawVector",
            "password",
            "phone",
            "phoneNumber");

    @Test
    void opponentViewTypeHasNoSensitiveComponents() {
        Set<String> names = Arrays.stream(OpponentView.class.getRecordComponents())
                .map(RecordComponent::getName)
                .map(n -> n.toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        for (String forbidden : FORBIDDEN_COMPONENT_NAMES) {
            assertFalse(
                    names.contains(forbidden.toLowerCase(Locale.ROOT)),
                    "OpponentView must not declare " + forbidden);
        }
        // Allowed public surface.
        assertTrue(names.contains("alias"));
        assertTrue(names.contains("avatarid"));
    }

    @Test
    void opponentNeverReceivesHiddenOptionalFieldsOrVector() {
        UUID accountId = UUID.randomUUID();
        UUID avatarId = UUID.randomUUID();
        ParticipantProfile row = new ParticipantProfile(
                accountId,
                "SafeAlias",
                "safealias",
                avatarId,
                Optional.of("Private bio with secrets"),
                Optional.of("EU"),
                Optional.of("TERTIARY"),
                "en",
                1,
                NOW,
                NOW);
        List<ProfileSetting> settings = List.of(
                new ProfileSetting(UUID.randomUUID(), accountId, Profile.FIELD_COUNTRY_BAND, true, false, NOW),
                new ProfileSetting(UUID.randomUUID(), accountId, Profile.FIELD_EDUCATION_BAND, false, true, NOW),
                new ProfileSetting(UUID.randomUUID(), accountId, Profile.FIELD_SELF_DESCRIPTION, false, false, NOW),
                new ProfileSetting(UUID.randomUUID(), accountId, Profile.FIELD_INTERESTS, false, true, NOW),
                // Matching-use for vector is owner-private control — never a vector payload.
                new ProfileSetting(UUID.randomUUID(), accountId, Profile.FIELD_AFFINITY_VECTOR, false, true, NOW));
        Profile profile = Profile.fromParticipant(row, settings, List.of());

        OpponentView view = OpponentProfileProjection.project(profile);

        assertEquals("SafeAlias", view.alias());
        assertEquals(avatarId, view.avatarId());
        // Visible country band only.
        assertEquals(Optional.of("EU"), view.countryBand());
        // Hidden education / bio / interests omitted.
        assertTrue(view.educationBand().isEmpty());
        assertTrue(view.selfDescription().isEmpty());
        assertTrue(view.interests().isEmpty());

        String serialised = view.toString().toLowerCase(Locale.ROOT);
        assertFalse(serialised.contains("email"));
        assertFalse(serialised.contains("provider"));
        assertFalse(serialised.contains("vector"));
        assertFalse(serialised.contains("private bio"));
        assertFalse(serialised.contains("tertiary"));
    }

    @Test
    void ownerFullProfileIsNotUsedAsOpponentWireShape() {
        // GetProfileResult is owner-editable and may include controls; opponent projection must not
        // expose matchingSettings.affinityVector as data, only public alias/avatar/visible fields.
        UUID accountId = UUID.randomUUID();
        Profile profile = Profile.create(accountId, Alias.of("PublicName"), UUID.randomUUID(), "ar", NOW);
        OpponentView view = OpponentProfileProjection.project(profile);
        assertEquals(accountId, view.accountId());
        assertTrue(view.countryBand().isEmpty());
        assertTrue(view.educationBand().isEmpty());
        assertTrue(view.selfDescription().isEmpty());
        assertTrue(view.interests().isEmpty());
    }
}
