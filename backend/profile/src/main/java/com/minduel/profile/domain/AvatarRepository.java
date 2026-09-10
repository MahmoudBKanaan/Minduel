package com.minduel.profile.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AvatarRepository {
    Avatar createDraft(Avatar avatar);

    Optional<Avatar> findByIdAndVersion(UUID avatarId, int version);

    List<Avatar> findActive();

    default boolean canSelect(UUID avatarId, UUID accountId) {
        return findActive().stream().anyMatch(avatar -> avatar.id().equals(avatarId));
    }

    boolean activate(UUID avatarId, int version);

    boolean retire(UUID avatarId, int version);
}
