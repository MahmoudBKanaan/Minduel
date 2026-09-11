package com.minduel.profile.application;

import com.minduel.profile.application.port.AliasCryptoPort;
import com.minduel.profile.application.port.ProfileAuditPort;
import com.minduel.profile.application.port.ProfileIdempotencyPort;
import com.minduel.profile.domain.Alias;
import com.minduel.profile.domain.AliasHistory;
import com.minduel.profile.domain.AliasHistoryRepository;
import com.minduel.profile.domain.AvatarRepository;
import com.minduel.profile.domain.ContentBoundary;
import com.minduel.profile.domain.ContentBoundaryRepository;
import com.minduel.profile.domain.ParticipantProfile;
import com.minduel.profile.domain.ParticipantProfileRepository;
import com.minduel.profile.domain.Profile;
import com.minduel.profile.domain.ProfileSetting;
import com.minduel.profile.domain.ProfileSettingRepository;
import com.minduel.profile.domain.ProfileTextRules;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Applies explicit patch fields with optimistic version checks, alias cooldown (3 / 30 days) and
 * audit (KB FR-004 / BR alias rate limit).
 */
@Service
public class UpdateProfileUseCase {
    public static final String OPERATION = "profile.patch";
    /** @deprecated use {@link AliasRateLimitProperties#DEFAULT_MAX_CHANGES} */
    public static final int ALIAS_CHANGES_PER_30_DAYS =
            com.minduel.profile.config.AliasRateLimitProperties.DEFAULT_MAX_CHANGES;
    /** @deprecated use {@link AliasRateLimitProperties#DEFAULT_WINDOW} */
    public static final Duration ALIAS_COOLDOWN_WINDOW =
            com.minduel.profile.config.AliasRateLimitProperties.DEFAULT_WINDOW;

    private final ParticipantProfileRepository profiles;
    private final ProfileSettingRepository settings;
    private final ContentBoundaryRepository boundaries;
    private final AvatarRepository avatars;
    private final AliasHistoryRepository aliasHistory;
    private final AliasCryptoPort aliasCrypto;
    private final ProfileAuditPort audit;
    private final ProfileIdempotencyPort idempotency;
    private final GetOwnProfileUseCase getOwnProfile;
    private final AliasRateLimitService aliasRateLimits;
    private final Clock clock;

    @org.springframework.beans.factory.annotation.Autowired
    public UpdateProfileUseCase(
            ParticipantProfileRepository profiles,
            ProfileSettingRepository settings,
            ContentBoundaryRepository boundaries,
            AvatarRepository avatars,
            AliasHistoryRepository aliasHistory,
            AliasCryptoPort aliasCrypto,
            ProfileAuditPort audit,
            ProfileIdempotencyPort idempotency,
            GetOwnProfileUseCase getOwnProfile,
            AliasRateLimitService aliasRateLimits,
            Clock clock) {
        this.profiles = Objects.requireNonNull(profiles, "profiles");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.boundaries = Objects.requireNonNull(boundaries, "boundaries");
        this.avatars = Objects.requireNonNull(avatars, "avatars");
        this.aliasHistory = Objects.requireNonNull(aliasHistory, "aliasHistory");
        this.aliasCrypto = Objects.requireNonNull(aliasCrypto, "aliasCrypto");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.idempotency = Objects.requireNonNull(idempotency, "idempotency");
        this.getOwnProfile = Objects.requireNonNull(getOwnProfile, "getOwnProfile");
        this.aliasRateLimits = Objects.requireNonNull(aliasRateLimits, "aliasRateLimits");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Backward-compatible constructor used by existing tests; uses production alias rate limits. */
    public UpdateProfileUseCase(
            ParticipantProfileRepository profiles,
            ProfileSettingRepository settings,
            ContentBoundaryRepository boundaries,
            AvatarRepository avatars,
            AliasHistoryRepository aliasHistory,
            AliasCryptoPort aliasCrypto,
            ProfileAuditPort audit,
            ProfileIdempotencyPort idempotency,
            GetOwnProfileUseCase getOwnProfile,
            Clock clock) {
        this(
                profiles,
                settings,
                boundaries,
                avatars,
                aliasHistory,
                aliasCrypto,
                audit,
                idempotency,
                getOwnProfile,
                new AliasRateLimitService(aliasHistory, clock),
                clock);
    }

    @Transactional
    public PatchProfileResult update(PatchProfileCommand command, ActorContext actorContext) {
        if (command == null || actorContext == null || actorContext.correlationId() == null) {
            throw new IllegalArgumentException("Profile command and actor context are required");
        }
        if (actorContext.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        PatchProfileResult result = updateOwned(command, actorContext);
        if (result == null || result.profile() == null || result.version() < 1) {
            throw new StateConflictException();
        }
        return result;
    }

    @Transactional
    public PatchProfileResult updateOwned(PatchProfileCommand command, ActorContext actorContext) {
        UUID accountId = actorContext.accountId().orElseThrow(AuthenticationFailureException::new);
        Optional<PatchProfileResult> replay =
                idempotency.find(accountId, OPERATION, command.idempotencyKey(), PatchProfileResult.class);
        if (replay.isPresent()) {
            return replay.get();
        }

        Instant now = clock.instant();
        var existing = profiles.findByAccountId(accountId);
        boolean creating = existing.isEmpty();
        ParticipantProfile current = existing.orElseGet(() -> {
            if (command.alias() == null || command.avatarId() == null) throw new IllegalArgumentException("Alias and avatar are required for a new profile");
            Alias initial = Alias.of(command.alias());
            if (profiles.findByCanonicalAlias(initial.canonical()).isPresent()) throw new StateConflictException();
            requireActiveAvatar(command.avatarId(), accountId);
            return new ParticipantProfile(accountId, initial.display(), initial.canonical(), command.avatarId(),
                    Optional.empty(), Optional.empty(), Optional.empty(), "en", 0, now, now);
        });

        String alias = current.alias();
        String aliasCanonical = current.aliasCanonical();
        UUID avatarId = current.avatarId();
        Optional<String> bio = current.bio();
        Optional<String> countryBand = current.countryBand();
        Optional<String> educationBand = current.educationBand();
        boolean aliasChanged = false;

        if (command.alias() != null) {
            Alias next = Alias.of(command.alias());
            if (!next.canonical().equals(current.aliasCanonical())) {
                enforceAliasCooldown(accountId, now);
                Optional<ParticipantProfile> taken = profiles.findByCanonicalAlias(next.canonical());
                if (taken.isPresent() && !taken.get().accountId().equals(accountId)) {
                    throw new StateConflictException();
                }
                alias = next.display();
                aliasCanonical = next.canonical();
                aliasChanged = true;
            }
        }
        if (command.avatarId() != null) {
            requireActiveAvatar(command.avatarId(), accountId);
            avatarId = command.avatarId();
        }
        if (command.bio() != null) {
            bio = command.bio().isBlank()
                    ? Optional.empty()
                    : Optional.of(ProfileTextRules.normalizeBio(command.bio()));
        }
        if (command.countryBand() != null) {
            countryBand = command.countryBand().isBlank()
                    ? Optional.empty()
                    : Optional.of(command.countryBand().trim());
        }
        if (command.educationBand() != null) {
            educationBand = command.educationBand().isBlank()
                    ? Optional.empty()
                    : Optional.of(command.educationBand().trim());
        }

        ParticipantProfile patched = new ParticipantProfile(
                accountId,
                alias,
                aliasCanonical,
                avatarId,
                bio,
                countryBand,
                educationBand,
                current.language(),
                current.version(),
                current.createdAt(),
                now);

        final ParticipantProfile saved;
        try {
            saved = creating ? profiles.create(patched) : profiles.update(patched);
        } catch (OptimisticLockingFailureException | org.springframework.dao.DataIntegrityViolationException ex) {
            throw new StateConflictException();
        }

        if (aliasChanged) {
            aliasHistory.append(new AliasHistory(
                    UUID.randomUUID(),
                    accountId,
                    aliasCrypto.encryptAlias(current.alias()),
                    aliasCrypto.lookupHash(current.aliasCanonical()),
                    now,
                    "USER_CHANGE"));
            audit.record(
                    actorContext.correlationId(),
                    accountId,
                    "profile.alias.change",
                    "participant_profile",
                    accountId.toString(),
                    Map.of("reason", "USER_CHANGE"));
        }

        applyVisibilityAndMatching(accountId, command, now);
        applyContentBoundaries(accountId, command, now);

        GetProfileResult profileView = getOwnProfile.getOwned(new GetProfileQuery(), actorContext);
        long resultVersion = saved.version() > current.version() ? saved.version() : current.version() + 1;
        if (resultVersion < 1) {
            resultVersion = 1;
        }
        PatchProfileResult result = new PatchProfileResult(profileView, resultVersion);
        audit.record(
                actorContext.correlationId(),
                accountId,
                "profile.patch",
                "participant_profile",
                accountId.toString(),
                Map.of("version", Long.toString(result.version())));
        idempotency.store(accountId, OPERATION, command.idempotencyKey(), result);
        return result;
    }

    private void enforceAliasCooldown(UUID accountId, Instant now) {
        aliasRateLimits.requireChangeAllowed(accountId);
    }

    private void requireActiveAvatar(UUID avatarId, UUID accountId) {
        if (!avatars.canSelect(avatarId, accountId)) throw new ObjectForbiddenException();
    }

    private void applyVisibilityAndMatching(UUID accountId, PatchProfileCommand command, Instant now) {
        if (command.visibility() != null) {
            upsertSetting(
                    accountId, Profile.FIELD_COUNTRY_BAND, command.visibility().countryBand(), null, now);
            upsertSetting(
                    accountId,
                    Profile.FIELD_EDUCATION_BAND,
                    command.visibility().educationBand(),
                    null,
                    now);
            upsertSetting(
                    accountId, Profile.FIELD_INTERESTS, command.visibility().interests(), null, now);
            upsertSetting(
                    accountId,
                    Profile.FIELD_SELF_DESCRIPTION,
                    command.visibility().bio(),
                    null,
                    now);
        }
        if (command.matchingUse() != null) {
            upsertSetting(
                    accountId,
                    Profile.FIELD_AFFINITY_VECTOR,
                    null,
                    command.matchingUse().affinityVector(),
                    now);
            upsertSetting(
                    accountId,
                    Profile.FIELD_INTERESTS,
                    null,
                    command.matchingUse().interests(),
                    now);
        }
    }

    private void upsertSetting(UUID accountId, String field, Boolean visible, Boolean matching, Instant now) {
        if (visible == null && matching == null) {
            return;
        }
        Optional<ProfileSetting> existing = settings.findByAccountAndField(accountId, field);
        if (existing.isEmpty()) {
            settings.create(new ProfileSetting(
                    UUID.randomUUID(),
                    accountId,
                    field,
                    visible != null && visible,
                    matching != null && matching,
                    now));
            return;
        }
        ProfileSetting current = existing.get();
        boolean nextVisible = visible != null ? visible : current.visible();
        boolean nextMatching = matching != null ? matching : current.matchingEnabled();
        if (!settings.updateControls(current, nextVisible, nextMatching)) {
            throw new StateConflictException();
        }
    }

    private void applyContentBoundaries(UUID accountId, PatchProfileCommand command, Instant now) {
        if (command.contentBoundaries() == null) {
            return;
        }
        Set<String> excluded = new HashSet<>();
        for (GetProfileResult.ContentBoundary boundary : command.contentBoundaries()) {
            excluded.add(boundary.name());
        }
        for (GetProfileResult.ContentBoundary code : GetProfileResult.ContentBoundary.values()) {
            boolean shouldExclude = excluded.contains(code.name());
            Optional<ContentBoundary> existing = boundaries.findByAccountAndCode(accountId, code.name());
            if (existing.isEmpty()) {
                if (shouldExclude) {
                    boundaries.create(new ContentBoundary(UUID.randomUUID(), accountId, code.name(), true, now));
                }
            } else if (existing.get().excluded() != shouldExclude) {
                if (!boundaries.updateExclusion(existing.get(), shouldExclude)) {
                    throw new StateConflictException();
                }
            }
        }
    }
}
