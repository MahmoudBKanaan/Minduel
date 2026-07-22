package com.minduel.profile.application;

import com.minduel.profile.domain.ContentBoundary;
import com.minduel.profile.domain.ContentBoundaryRepository;
import com.minduel.profile.domain.ParticipantProfile;
import com.minduel.profile.domain.ParticipantProfileRepository;
import com.minduel.profile.domain.Profile;
import com.minduel.profile.domain.ProfileSetting;
import com.minduel.profile.domain.ProfileSettingRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Returns the authenticated account's own editable profile and controls (KB FR-004 / FR-005). Public
 * alias/avatar are always returned; optional private fields and per-field settings are owner-only.
 */
@Service
public class GetOwnProfileUseCase {
    private final ParticipantProfileRepository profiles;
    private final ProfileSettingRepository settings;
    private final ContentBoundaryRepository boundaries;

    public GetOwnProfileUseCase(
            ParticipantProfileRepository profiles,
            ProfileSettingRepository settings,
            ContentBoundaryRepository boundaries) {
        this.profiles = Objects.requireNonNull(profiles, "profiles");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.boundaries = Objects.requireNonNull(boundaries, "boundaries");
    }

    public GetProfileResult get(GetProfileQuery query, ActorContext actorContext) {
        if (query == null || actorContext == null || actorContext.correlationId() == null) {
            throw new IllegalArgumentException("Profile query and actor context are required");
        }
        if (actorContext.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        GetProfileResult result = getOwned(query, actorContext);
        if (result == null
                || result.alias() == null
                || result.alias().isBlank()
                || result.alias().length() > 120
                || result.avatarId() == null
                || result.optionalFields() == null
                || result.visibilitySettings() == null
                || result.matchingSettings() == null
                || result.language() == null
                || result.contentBoundaries() == null
                || result.contentBoundaries().size() > 16
                || result.optionalFields().interests().size() > 20) {
            throw new StateConflictException();
        }
        return result;
    }

    @Transactional(readOnly = true)
    public GetProfileResult getOwned(GetProfileQuery query, ActorContext actorContext) {
        UUID accountId = actorContext.accountId().orElseThrow(AuthenticationFailureException::new);
        ParticipantProfile row = profiles
                .findByAccountId(accountId)
                .orElseThrow(ObjectForbiddenException::new);
        List<ProfileSetting> settingRows = settings.findByAccount(accountId);
        List<ContentBoundary> boundaryRows = boundaries.findExcludedByAccount(accountId);

        Profile profile = Profile.fromParticipant(row, settingRows, boundaryRows);
        return toResult(profile);
    }

    private static GetProfileResult toResult(Profile profile) {
        Profile.FieldSetting country = profile.settingFor(Profile.FIELD_COUNTRY_BAND);
        Profile.FieldSetting education = profile.settingFor(Profile.FIELD_EDUCATION_BAND);
        Profile.FieldSetting interests = profile.settingFor(Profile.FIELD_INTERESTS);
        Profile.FieldSetting selfDescription = profile.settingFor(Profile.FIELD_SELF_DESCRIPTION);
        Profile.FieldSetting affinity = profile.settingFor(Profile.FIELD_AFFINITY_VECTOR);

        String bio = profile.privateFields().bio().orElse(null);
        String countryBand = profile.privateFields().countryBand().orElse(null);
        String educationBand = profile.privateFields().educationBand().orElse(null);

        List<GetProfileResult.ContentBoundary> boundaries = new ArrayList<>();
        for (String code : profile.excludedContentBoundaries()) {
            mapBoundary(code).ifPresent(boundaries::add);
        }

        return new GetProfileResult(
                profile.alias().display(),
                profile.avatarId(),
                new GetProfileResult.OptionalFields(
                        countryBand, educationBand, profile.privateFields().interests(), bio),
                new GetProfileResult.VisibilitySettings(
                        country.visible(), education.visible(), interests.visible(), selfDescription.visible()),
                new GetProfileResult.MatchingSettings(affinity.matchingEnabled(), interests.matchingEnabled()),
                GetProfileResult.Language.valueOf(profile.language()),
                boundaries);
    }

    private static Optional<GetProfileResult.ContentBoundary> mapBoundary(String code) {
        try {
            return Optional.of(GetProfileResult.ContentBoundary.valueOf(code.trim().toUpperCase(Locale.ROOT)));
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }
}
