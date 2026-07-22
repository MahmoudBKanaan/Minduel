package com.minduel.profile.domain;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Participant profile aggregate (KB D-002 / FR-004 / FR-005). Public identity (alias + curated
 * avatar) is separated from optional private fields and per-field visibility/matching settings.
 */
public final class Profile {
    private final UUID accountId;
    private final PublicIdentity publicIdentity;
    private final OptionalPrivateFields privateFields;
    private final Map<String, FieldSetting> fieldSettings;
    private final String language;
    private final List<String> excludedContentBoundaries;
    private final long version;
    private final Instant createdAt;
    private final Instant updatedAt;

    private Profile(
            UUID accountId,
            PublicIdentity publicIdentity,
            OptionalPrivateFields privateFields,
            Map<String, FieldSetting> fieldSettings,
            String language,
            List<String> excludedContentBoundaries,
            long version,
            Instant createdAt,
            Instant updatedAt) {
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.publicIdentity = Objects.requireNonNull(publicIdentity, "publicIdentity");
        this.privateFields = Objects.requireNonNull(privateFields, "privateFields");
        this.fieldSettings = Collections.unmodifiableMap(new LinkedHashMap<>(fieldSettings));
        if (!"en".equals(language) && !"ar".equals(language)) {
            throw new IllegalArgumentException("language must be en or ar");
        }
        this.language = language;
        this.excludedContentBoundaries = List.copyOf(excludedContentBoundaries);
        if (version < 0) {
            throw new IllegalArgumentException("version must be nonnegative");
        }
        this.version = version;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    public static Profile create(
            UUID accountId,
            Alias alias,
            UUID avatarId,
            String language,
            Instant now) {
        return new Profile(
                accountId,
                new PublicIdentity(alias, avatarId),
                OptionalPrivateFields.empty(),
                defaultFieldSettings(now),
                language,
                List.of(),
                0,
                now,
                now);
    }

    public static Profile fromParticipant(
            ParticipantProfile row,
            List<ProfileSetting> settings,
            List<ContentBoundary> boundaries) {
        Objects.requireNonNull(row, "row");
        Alias alias = Alias.of(row.alias());
        if (!alias.canonical().equals(row.aliasCanonical())) {
            throw new IllegalArgumentException("stored aliasCanonical does not match display alias");
        }
        Map<String, FieldSetting> map = defaultFieldSettings(row.updatedAt());
        for (ProfileSetting setting : settings) {
            map.put(
                    setting.fieldName(),
                    new FieldSetting(setting.visible(), setting.matchingEnabled(), setting.updatedAt()));
        }
        List<String> excluded = boundaries.stream()
                .filter(ContentBoundary::excluded)
                .map(ContentBoundary::boundaryCode)
                .toList();
        return new Profile(
                row.accountId(),
                new PublicIdentity(alias, row.avatarId()),
                new OptionalPrivateFields(row.bio(), row.countryBand(), row.educationBand(), List.of()),
                map,
                row.language(),
                excluded,
                row.version(),
                row.createdAt(),
                row.updatedAt());
    }

    public UUID accountId() {
        return accountId;
    }

    public PublicIdentity publicIdentity() {
        return publicIdentity;
    }

    public Alias alias() {
        return publicIdentity.alias();
    }

    public UUID avatarId() {
        return publicIdentity.avatarId();
    }

    public OptionalPrivateFields privateFields() {
        return privateFields;
    }

    public Map<String, FieldSetting> fieldSettings() {
        return fieldSettings;
    }

    public FieldSetting settingFor(String fieldName) {
        return fieldSettings.getOrDefault(
                fieldName, new FieldSetting(false, false, updatedAt));
    }

    public String language() {
        return language;
    }

    public List<String> excludedContentBoundaries() {
        return excludedContentBoundaries;
    }

    public long version() {
        return version;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    /** Public surface only — alias and curated avatar. */
    public record PublicIdentity(Alias alias, UUID avatarId) {
        public PublicIdentity {
            Objects.requireNonNull(alias, "alias");
            Objects.requireNonNull(avatarId, "avatarId");
        }
    }

    /** Optional private / semi-private fields; visibility controlled per field. */
    public record OptionalPrivateFields(
            Optional<String> bio,
            Optional<String> countryBand,
            Optional<String> educationBand,
            List<String> interests) {
        public OptionalPrivateFields {
            bio = Objects.requireNonNull(bio, "bio");
            countryBand = Objects.requireNonNull(countryBand, "countryBand");
            educationBand = Objects.requireNonNull(educationBand, "educationBand");
            interests = List.copyOf(Objects.requireNonNull(interests, "interests"));
            if (interests.size() > 20) {
                throw new IllegalArgumentException("interests must contain at most 20 entries");
            }
        }

        public static OptionalPrivateFields empty() {
            return new OptionalPrivateFields(Optional.empty(), Optional.empty(), Optional.empty(), List.of());
        }
    }

    /** Per-field visibility and matching-use controls (privacy by default: both false). */
    public record FieldSetting(boolean visible, boolean matchingEnabled, Instant updatedAt) {
        public FieldSetting {
            Objects.requireNonNull(updatedAt, "updatedAt");
        }
    }

    public static final String FIELD_COUNTRY_BAND = "country_band";
    public static final String FIELD_EDUCATION_BAND = "education_band";
    public static final String FIELD_INTERESTS = "interests";
    public static final String FIELD_SELF_DESCRIPTION = "self_description";
    public static final String FIELD_AFFINITY_VECTOR = "affinity_vector";

    private static Map<String, FieldSetting> defaultFieldSettings(Instant at) {
        Map<String, FieldSetting> map = new LinkedHashMap<>();
        FieldSetting hidden = new FieldSetting(false, false, at);
        map.put(FIELD_COUNTRY_BAND, hidden);
        map.put(FIELD_EDUCATION_BAND, hidden);
        map.put(FIELD_INTERESTS, hidden);
        map.put(FIELD_SELF_DESCRIPTION, hidden);
        map.put(FIELD_AFFINITY_VECTOR, new FieldSetting(false, false, at));
        return map;
    }
}
