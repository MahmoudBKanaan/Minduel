package com.minduel.profile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.profile.application.AvatarCatalogueService;
import com.minduel.profile.application.AvatarCatalogueService.CuratedAvatarView;
import com.minduel.profile.application.AvatarCatalogueService.Language;
import com.minduel.profile.domain.Avatar;
import com.minduel.profile.domain.AvatarRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Avatar catalogue: inactive and unlicensed assets are never returned (KB FR-004 curated avatars
 * only).
 */
final class AvatarCatalogueTest {
    private static final String HASH = "b".repeat(64);

    private InMemoryAvatars avatars;
    private AvatarCatalogueService catalogue;
    private UUID activeLicensed;

    @BeforeEach
    void setUp() {
        avatars = new InMemoryAvatars();
        catalogue = new AvatarCatalogueService(avatars);
        activeLicensed = UUID.randomUUID();
        avatars.add(ok(activeLicensed, "ACTIVE", "licence:cc-by-4.0"));
        avatars.add(ok(UUID.randomUUID(), "DRAFT", "licence:cc-by-4.0"));
        avatars.add(ok(UUID.randomUUID(), "RETIRED", "licence:cc-by-4.0"));
        avatars.add(ok(UUID.randomUUID(), "ACTIVE", "bad licence with spaces!!!"));
        // ACTIVE but empty licence rejected by domain constructor — not stored.
        tryAdd(UUID.randomUUID(), "ACTIVE", "  ");
    }

    @Test
    void neverReturnsInactiveOrUnlicensedAssets() {
        List<CuratedAvatarView> en = catalogue.listActive(Language.en);
        assertEquals(1, en.size());
        assertEquals(activeLicensed, en.getFirst().id());
        assertEquals("licence:cc-by-4.0", en.getFirst().licenceRef());

        Set<UUID> returned = en.stream().map(CuratedAvatarView::id).collect(Collectors.toSet());
        for (Avatar stored : avatars.rows) {
            if (!"ACTIVE".equals(stored.lifecycle())) {
                assertTrue(!returned.contains(stored.id()), "inactive avatar leaked: " + stored.lifecycle());
            }
            if (stored.licenceRef() != null && stored.licenceRef().contains(" ")) {
                assertTrue(!returned.contains(stored.id()), "unlicensed/invalid licence leaked");
            }
        }
    }

    @Test
    void emptyCatalogueWhenOnlyDraftOrRetired() {
        avatars.rows.removeIf(a -> a.id().equals(activeLicensed));
        assertTrue(catalogue.listActive(Language.ar).isEmpty());
        assertTrue(catalogue.listActive("en").isEmpty());
    }

    private void tryAdd(UUID id, String lifecycle, String licence) {
        try {
            avatars.add(ok(id, lifecycle, licence));
        } catch (RuntimeException ignored) {
            // Domain rejects invalid licence rows.
        }
    }

    private static Avatar ok(UUID id, String lifecycle, String licence) {
        return new Avatar(
                id,
                1,
                "avatars/" + id,
                "Alt EN",
                "نص عربي",
                lifecycle,
                licence,
                HASH);
    }

    static final class InMemoryAvatars implements AvatarRepository {
        final List<Avatar> rows = new ArrayList<>();

        void add(Avatar avatar) {
            rows.add(avatar);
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
            // Repository may return ACTIVE rows; catalogue still filters licence validity.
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
