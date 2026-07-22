package com.minduel.profile.api;

import com.minduel.profile.api.model.GetProfileRequest;
import com.minduel.profile.api.model.GetProfileResponse;
import com.minduel.profile.api.model.PatchProfileRequest;
import com.minduel.profile.api.model.PatchProfileResponse;
import com.minduel.profile.application.ActorContext;
import com.minduel.profile.application.ActorContextResolver;
import com.minduel.profile.application.GetOwnProfileUseCase;
import com.minduel.profile.application.GetProfileQuery;
import com.minduel.profile.application.GetProfileResult;
import com.minduel.profile.application.PatchProfileCommand;
import com.minduel.profile.application.PatchProfileResult;
import com.minduel.profile.application.UpdateProfileUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/profile")
@Validated
public final class ProfileController {
    private final GetOwnProfileUseCase getProfile;
    private final UpdateProfileUseCase updateProfile;
    private final ActorContextResolver actorContexts;

    public ProfileController(
            GetOwnProfileUseCase getProfile,
            UpdateProfileUseCase updateProfile,
            ActorContextResolver actorContexts) {
        this.getProfile = getProfile;
        this.updateProfile = updateProfile;
        this.actorContexts = actorContexts;
    }

    @PatchMapping
    public ResponseEntity<PatchProfileResponse> patchProfile(
            @Valid @RequestBody PatchProfileRequest request,
            @RequestHeader("Idempotency-Key")
                    @Size(min = 16, max = 128)
                    @Pattern(regexp = "^[A-Za-z0-9._~-]+$")
                    String idempotencyKey,
            @RequestHeader(value = "X-Correlation-Id", required = false) String clientCorrelationId) {
        ActorContext actor = actorContexts.resolve(Optional.ofNullable(clientCorrelationId));
        PatchProfileResult result = updateProfile.update(toCommand(request, idempotencyKey), actor);
        GetProfileResponse profile = map(result.profile(), new GetProfileRequest());
        PatchProfileResponse response = new PatchProfileResponse(
                profile.alias(),
                profile.avatarId(),
                profile.optionalFields(),
                profile.visibilitySettings(),
                profile.matchingSettings(),
                profile.language(),
                profile.contentBoundaries(),
                result.version());
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(response);
    }

    private static PatchProfileCommand toCommand(PatchProfileRequest request, String idempotencyKey) {
        PatchProfileCommand.Visibility visibility = request.visibility() == null
                ? null
                : new PatchProfileCommand.Visibility(
                        request.visibility().countryBand(),
                        request.visibility().educationBand(),
                        request.visibility().interests(),
                        request.visibility().bio());
        PatchProfileCommand.MatchingUse matchingUse = request.matchingUse() == null
                ? null
                : new PatchProfileCommand.MatchingUse(
                        request.matchingUse().affinityVector(), request.matchingUse().interests());
        return new PatchProfileCommand(
                request.alias(),
                request.avatarId(),
                request.bio(),
                request.countryBand(),
                request.educationBand(),
                request.interests(),
                visibility,
                matchingUse,
                request.contentBoundaries() == null
                        ? null
                        : request.contentBoundaries().stream()
                                .map(boundary -> GetProfileResult.ContentBoundary.valueOf(boundary.name()))
                                .toList(),
                idempotencyKey);
    }

    @GetMapping
    public ResponseEntity<GetProfileResponse> getProfile(
            @RequestHeader(value = "X-Correlation-Id", required = false) String clientCorrelationId) {
        ActorContext actor = actorContexts.resolve(Optional.ofNullable(clientCorrelationId));
        GetProfileRequest request = new GetProfileRequest();
        GetProfileResult result = getProfile.get(new GetProfileQuery(), actor);
        GetProfileResponse response = map(result, request);
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(response);
    }

    private static GetProfileResponse map(GetProfileResult result, GetProfileRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Request boundary is required");
        }
        return new GetProfileResponse(
                result.alias(),
                result.avatarId(),
                new GetProfileResponse.OptionalFields(
                        result.optionalFields().countryBand(),
                        result.optionalFields().education(),
                        result.optionalFields().interests(),
                        result.optionalFields().selfDescription()),
                new GetProfileResponse.VisibilitySettings(
                        result.visibilitySettings().countryBand(),
                        result.visibilitySettings().education(),
                        result.visibilitySettings().interests(),
                        result.visibilitySettings().selfDescription()),
                new GetProfileResponse.MatchingSettings(
                        result.matchingSettings().affinityVector(), result.matchingSettings().interests()),
                GetProfileResponse.Language.valueOf(result.language().name()),
                result.contentBoundaries().stream()
                        .map(boundary -> GetProfileResponse.ContentBoundary.valueOf(boundary.name()))
                        .toList());
    }
}
