package com.minduel.profile.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.profile.application.AvatarCatalogueService.CuratedAvatarView;
import com.minduel.profile.application.AvatarCatalogueService.Language;
import com.minduel.profile.domain.Avatar;
import com.minduel.profile.domain.AvatarRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class AvatarCatalogueServiceTest {
    private static final String HASH = "a".repeat(64);

    private InMemoryAvatars avatars;
    private AvatarCatalogueService catalogue;

    @BeforeEach
    void setUp() {
        avatars = new InMemoryAvatars();
        catalogue = new AvatarCatalogueService(avatars);
    }

    @Test
    void returnsOnlyActiveCuratedAvatarsWithLocalisedAltAndValidLicence() {
        UUID activeId = UUID.randomUUID();
        avatars.add(avatar(activeId, "ACTIVE", "licence:cc-by-4.0", "Falcon", "صقر"));
        avatars.add(avatar(UUID.randomUUID(), "DRAFT", "licence:cc-by-4.0", "Draft EN", "مسودة"));
        avatars.add(avatar(UUID.randomUUID(), "RETIRED", "licence:cc-by-4.0", "Old EN", "قديم"));
        avatars.add(avatar(UUID.randomUUID(), "ACTIVE", " ", "Bad licence", "رخصة")); // invalid licence
        avatars.add(avatar(UUID.randomUUID(), "ACTIVE", "ok-licence", "  ", "نص")); // blank alt en fails domain

        List<CuratedAvatarView> en = catalogue.listActive(Language.en);
        assertEquals(1, en.size());
        assertEquals(activeId, en.getFirst().id());
        assertEquals("Falcon", en.getFirst().altText());
        assertEquals("licence:cc-by-4.0", en.getFirst().licenceRef());

        List<CuratedAvatarView> ar = catalogue.listActive("ar");
        assertEquals(1, ar.size());
        assertEquals("صقر", ar.getFirst().altText());
    }

    @Test
    void rejectsUnsupportedLanguage() {
        assertThrows(IllegalArgumentException.class, () -> catalogue.listActive("fr"));
    }

    @Test
    void emptyWhenNoEligibleActiveAvatars() {
        avatars.add(avatar(UUID.randomUUID(), "DRAFT", "licence:x", "A", "ب"));
        assertTrue(catalogue.listActive(Language.en).isEmpty());
    }

    private static Avatar avatar(UUID id, String lifecycle, String licence, String altEn, String altAr) {
        try {
            return new Avatar(id, 1, "asset/" + id, altEn, altAr, lifecycle, licence, HASH);
        } catch (IllegalArgumentException ex) {
            // Represent invalid catalogue rows that never enter the repository.
            return null;
        }
    }

    static final class InMemoryAvatars implements AvatarRepository {
        final List<Avatar> rows = new ArrayList<>();

        void add(Avatar avatar) {
            if (avatar != null) {
                rows.add(avatar);
            }
        }

        @Override
        public Avatar createDraft(Avatar avatar) {
            rows.add(avatar);
            return avatar;
        }

        @Override
        public Optional<Avatar> findByIdAndVersion(UUID avatarId, int version) {
            return rows.stream()
                    .filter(a -> a.id().equals(avatarId) && a.version() == version)
                    .findFirst();
        }

        @Override
        public List<Avatar> findActive() {
            return rows.stream().filter(a -> "ACTIVE".equals(a.lifecycle())).toList();
        }

        @Override
        public boolean activate(UUID avatarId, int version) {
            return false;
        }

        @Override
        public boolean retire(UUID avatarId, int version) {
            return false;
        }
    }
}
