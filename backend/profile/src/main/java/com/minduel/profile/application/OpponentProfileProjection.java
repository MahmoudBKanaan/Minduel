package com.minduel.profile.application;

import com.minduel.profile.domain.Profile;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Opponent-safe public projection (KB D-002 / privacy). Never includes email, provider identity,
 * optional fields hidden by the owner, or affinity-vector material.
 */
public final class OpponentProfileProjection {
    private OpponentProfileProjection() {}

    public record OpponentView(
            UUID accountId,
            String alias,
            UUID avatarId,
            Optional<String> countryBand,
            Optional<String> educationBand,
            List<String> interests,
            Optional<String> selfDescription) {
        public OpponentView {
            Objects.requireNonNull(accountId, "accountId");
            Objects.requireNonNull(alias, "alias");
            Objects.requireNonNull(avatarId, "avatarId");
            countryBand = Objects.requireNonNull(countryBand, "countryBand");
            educationBand = Objects.requireNonNull(educationBand, "educationBand");
            interests = List.copyOf(Objects.requireNonNull(interests, "interests"));
            selfDescription = Objects.requireNonNull(selfDescription, "selfDescription");
        }
    }

    public static OpponentView project(Profile profile) {
        Objects.requireNonNull(profile, "profile");
        Profile.FieldSetting country = profile.settingFor(Profile.FIELD_COUNTRY_BAND);
        Profile.FieldSetting education = profile.settingFor(Profile.FIELD_EDUCATION_BAND);
        Profile.FieldSetting interests = profile.settingFor(Profile.FIELD_INTERESTS);
        Profile.FieldSetting self = profile.settingFor(Profile.FIELD_SELF_DESCRIPTION);

        return new OpponentView(
                profile.accountId(),
                profile.alias().display(),
                profile.avatarId(),
                country.visible() ? profile.privateFields().countryBand() : Optional.empty(),
                education.visible() ? profile.privateFields().educationBand() : Optional.empty(),
                interests.visible() ? profile.privateFields().interests() : List.of(),
                self.visible() ? profile.privateFields().bio() : Optional.empty());
    }
}
