package com.minduel.profile.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Private profile persistence model; API responses use participant-safe contract records. */
@Entity
@Table(name = "participant_profile", schema = "minduel")
public class ParticipantProfileEntity {
    @Id
    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "alias", nullable = false, length = 120)
    private String alias;

    @Column(name = "alias_canonical", nullable = false, length = 120)
    private String aliasCanonical;

    @Column(name = "avatar_id", nullable = false)
    private UUID avatarId;

    @Column(name = "bio", length = 1200)
    private String bio;

    @Column(name = "country_band", length = 40)
    private String countryBand;

    @Column(name = "education_band", length = 40)
    private String educationBand;

    @Column(name = "language", nullable = false, columnDefinition = "char(2)")
    @JdbcTypeCode(SqlTypes.CHAR)
    private String language;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ParticipantProfileEntity() {}

    public ParticipantProfileEntity(
            UUID accountId,
            String alias,
            String aliasCanonical,
            UUID avatarId,
            String bio,
            String countryBand,
            String educationBand,
            String language,
            Instant createdAt,
            Instant updatedAt) {
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        synchronize(alias, aliasCanonical, avatarId, bio, countryBand, educationBand, language, updatedAt);
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public UUID getAccountId() {
        return accountId;
    }

    public String getAlias() {
        return alias;
    }

    public String getAliasCanonical() {
        return aliasCanonical;
    }

    public UUID getAvatarId() {
        return avatarId;
    }

    public String getBio() {
        return bio;
    }

    public String getCountryBand() {
        return countryBand;
    }

    public String getEducationBand() {
        return educationBand;
    }

    public String getLanguage() {
        return language;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    void synchronize(
            String alias,
            String aliasCanonical,
            UUID avatarId,
            String bio,
            String countryBand,
            String educationBand,
            String language,
            Instant updatedAt) {
        this.alias = Objects.requireNonNull(alias, "alias");
        this.aliasCanonical = Objects.requireNonNull(aliasCanonical, "aliasCanonical");
        this.avatarId = Objects.requireNonNull(avatarId, "avatarId");
        this.bio = bio;
        this.countryBand = countryBand;
        this.educationBand = educationBand;
        this.language = Objects.requireNonNull(language, "language");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }
}
