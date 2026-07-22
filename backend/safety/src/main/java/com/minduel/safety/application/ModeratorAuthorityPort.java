package com.minduel.safety.application;

import com.minduel.safety.domain.ModerationAction;
import java.util.UUID;

/** Moderator role checks, access revocation and user notification (KB §15 / §25). */
public interface ModeratorAuthorityPort {
    boolean isModerator(UUID accountId);

    void revokeAccessWhereNecessary(UUID targetAccountId, ModerationAction.Type actionType);

    void notifyUserOfAction(UUID targetAccountId, UUID actionId, String actionType, String reasonCode);
}
