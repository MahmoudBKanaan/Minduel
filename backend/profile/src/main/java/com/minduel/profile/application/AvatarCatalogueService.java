package com.minduel.profile.application;

import com.minduel.profile.domain.Avatar;
import com.minduel.profile.domain.AvatarRepository;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Returns only active curated avatars with localised alt text and a valid licence reference (KB
 * FR-004 — no user-uploaded images in V1).
 */
@Service
public class AvatarCatalogueService {
    private static final Pattern LICENCE_REF = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._:/-]{2,254}$");

    private final AvatarRepository avatars;

    public AvatarCatalogueService(AvatarRepository avatars) {
        this.avatars = Objects.requireNonNull(avatars, "avatars");
    }

    public enum Language {
        en,
        ar
    }

    /** Public catalogue row safe for clients. */
    public record CuratedAvatarView(
            UUID id, int version, String assetKey, String altText, String licenceRef, String contentHash) {}

    @Transactional(readOnly = true)
    public List<CuratedAvatarView> listActive(Language language) {
        Objects.requireNonNull(language, "language");
        return avatars.findActive().stream()
                .filter(this::isCatalogueEligible)
                .map(avatar -> toView(avatar, language))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CuratedAvatarView> listActive(String languageTag) {
        Objects.requireNonNull(languageTag, "languageTag");
        String normalised = languageTag.strip().toLowerCase(Locale.ROOT);
        Language language =
                switch (normalised) {
                    case "en" -> Language.en;
                    case "ar" -> Language.ar;
                    default -> throw new IllegalArgumentException("language must be en or ar");
                };
        return listActive(language);
    }

    private boolean isCatalogueEligible(Avatar avatar) {
        if (!"ACTIVE".equals(avatar.lifecycle())) {
            return false;
        }
        if (avatar.licenceRef() == null || avatar.licenceRef().isBlank()) {
            return false;
        }
        if (!LICENCE_REF.matcher(avatar.licenceRef().strip()).matches()) {
            return false;
        }
        if (avatar.contentHash() == null || !avatar.contentHash().matches("[0-9a-f]{64}")) {
            return false;
        }
        if (avatar.altEn() == null
                || avatar.altEn().isBlank()
                || avatar.altAr() == null
                || avatar.altAr().isBlank()) {
            return false;
        }
        return true;
    }

    private static CuratedAvatarView toView(Avatar avatar, Language language) {
        String alt = language == Language.ar ? avatar.altAr() : avatar.altEn();
        return new CuratedAvatarView(
                avatar.id(), avatar.version(), avatar.assetKey(), alt, avatar.licenceRef(), avatar.contentHash());
    }
}
