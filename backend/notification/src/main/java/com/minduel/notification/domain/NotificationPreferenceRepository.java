package com.minduel.notification.domain;

import java.util.Optional;
import java.util.UUID;

public interface NotificationPreferenceRepository {
    NotificationPreference create(NotificationPreference preference);

    Optional<NotificationPreference> findByAccountId(UUID accountId);

    /**
     * Conditionally updates preferences when the stored version matches. Returns true only when one
     * row was updated (optimistic single-writer semantics).
     */
    boolean update(
            UUID accountId,
            long expectedVersion,
            boolean matchEnabled,
            boolean securityEnabled,
            boolean moderationEnabled,
            boolean operationsEnabled,
            boolean marketingEnabled);
}
