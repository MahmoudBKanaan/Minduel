package com.minduel.profile.infrastructure.persistence;

import com.minduel.profile.domain.Avatar;
import com.minduel.profile.domain.AvatarRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AvatarRepositoryAdapter implements AvatarRepository {
    private final SpringDataAvatarRepository avatars;
    private final EntityManager entityManager;

    AvatarRepositoryAdapter(SpringDataAvatarRepository avatars, EntityManager entityManager) {
        this.avatars = avatars;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public Avatar createDraft(Avatar avatar) {
        if (!"DRAFT".equals(avatar.lifecycle())) {
            throw new IllegalArgumentException("new avatars must be drafts");
        }
        AvatarEntity entity = new AvatarEntity(
                avatar.id(),
                avatar.version(),
                avatar.assetKey(),
                avatar.altEn(),
                avatar.altAr(),
                avatar.lifecycle(),
                avatar.licenceRef(),
                avatar.contentHash());
        entityManager.persist(entity);
        entityManager.flush();
        return toDomain(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Avatar> findByIdAndVersion(UUID avatarId, int version) {
        return avatars.findByIdAndVersion(avatarId, version).map(AvatarRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Avatar> findActive() {
        return avatars.findByLifecycleOrderByVersionDesc("ACTIVE").stream()
                .map(AvatarRepositoryAdapter::toDomain)
                .filter(avatar -> !avatar.assetKey().startsWith("profile-upload/"))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean canSelect(UUID avatarId, UUID accountId) {
        var avatar = avatars.findById(avatarId);
        if (avatar.isEmpty() || !"ACTIVE".equals(avatar.get().getLifecycle())) return false;
        if (!avatar.get().getAssetKey().startsWith("profile-upload/")) return true;
        return !entityManager.createNativeQuery("SELECT 1 FROM minduel.profile_avatar_image WHERE avatar_id=:id AND account_id=:owner")
                .setParameter("id", avatarId).setParameter("owner", accountId).getResultList().isEmpty();
    }

    @Override
    @Transactional
    public boolean activate(UUID avatarId, int version) {
        return avatars.activateDraft(avatarId, version) == 1;
    }

    @Override
    @Transactional
    public boolean retire(UUID avatarId, int version) {
        return avatars.retireActive(avatarId, version) == 1;
    }

    private static Avatar toDomain(AvatarEntity entity) {
        return new Avatar(
                entity.getId(),
                entity.getVersion(),
                entity.getAssetKey(),
                entity.getAltEn(),
                entity.getAltAr(),
                entity.getLifecycle(),
                entity.getLicenceRef(),
                entity.getContentHash());
    }
}
