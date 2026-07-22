package com.minduel.profile.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AvatarRepository {
    Avatar createDraft(Avatar avatar);

    Optional<Avatar> findByIdAndVersion(UUID avatarId, int version);

    List<Avatar> findActive();

    boolean activate(UUID avatarId, int version);

    boolean retire(UUID avatarId, int version);
}
