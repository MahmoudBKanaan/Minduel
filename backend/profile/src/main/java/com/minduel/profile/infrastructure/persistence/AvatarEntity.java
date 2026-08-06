package com.minduel.profile.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Curated avatar persistence model; API responses use public avatar contract records. */
@Entity
@Table(name = "avatar", schema = "minduel")
public class AvatarEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "version", nullable = false, updatable = false)
    private int version;

    @Column(name = "asset_key", nullable = false, length = 255)
    private String assetKey;

    @Column(name = "alt_en", nullable = false, length = 200)
    private String altEn;

    @Column(name = "alt_ar", nullable = false, length = 200)
    private String altAr;

    @Column(name = "lifecycle", nullable = false, length = 20)
    private String lifecycle;

    @Column(name = "licence_ref", nullable = false, length = 255)
    private String licenceRef;

    @Column(name = "content_hash", nullable = false, columnDefinition = "char(64)")
    @JdbcTypeCode(SqlTypes.CHAR)
    private String contentHash;

    protected AvatarEntity() {}

    public AvatarEntity(
            UUID id,
            int version,
            String assetKey,
            String altEn,
            String altAr,
            String lifecycle,
            String licenceRef,
            String contentHash) {
        this.id = Objects.requireNonNull(id, "id");
        if (version <= 0) {
            throw new IllegalArgumentException("version must be positive");
        }
        this.version = version;
        this.assetKey = requireNonBlank(assetKey, "assetKey");
        this.altEn = requireNonBlank(altEn, "altEn");
        this.altAr = requireNonBlank(altAr, "altAr");
        this.lifecycle = requireLifecycle(lifecycle);
        this.licenceRef = requireNonBlank(licenceRef, "licenceRef");
        this.contentHash = requireSha256(contentHash);
    }

    public UUID getId() {
        return id;
    }

    public int getVersion() {
        return version;
    }

    public String getAssetKey() {
        return assetKey;
    }

    public String getAltEn() {
        return altEn;
    }

    public String getAltAr() {
        return altAr;
    }

    public String getLifecycle() {
        return lifecycle;
    }

    public String getLicenceRef() {
        return licenceRef;
    }

    public String getContentHash() {
        return contentHash;
    }

    private static String requireLifecycle(String value) {
        if (!"DRAFT".equals(value) && !"ACTIVE".equals(value) && !"RETIRED".equals(value)) {
            throw new IllegalArgumentException("unsupported avatar lifecycle");
        }
        return value;
    }

    private static String requireNonBlank(String value, String name) {
        String required = Objects.requireNonNull(value, name);
        if (required.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return required;
    }

    private static String requireSha256(String value) {
        String required = Objects.requireNonNull(value, "contentHash");
        if (!required.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("contentHash must be a lowercase SHA-256 value");
        }
        return required;
    }
}
