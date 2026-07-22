package com.minduel.notification.application;

public interface GetNotificationPreferencesUseCase {
    /** Repeating this owned preferences query is side-effect free and idempotent. */
    default NotificationPreferencesResult get(GetNotificationPreferencesQuery query, ActorContext actor) {
        if (query == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Query and actor context required");
        }
        if (actor.accountId().isEmpty()) throw new AuthenticationFailureException();
        NotificationPreferencesResult result = getOwnedPreferences(query, actor);
        if (result == null || result.version() < 0) throw new StateConflictException();
        return result;
    }

    GetNotificationPreferencesUseCase.NotificationDeliveryPolicy MANDATORY_DELIVERY_POLICY =
            new NotificationDeliveryPolicy(true, true, true);

    NotificationPreferencesResult getOwnedPreferences(GetNotificationPreferencesQuery query, ActorContext actor);

    /** Mandatory transactional delivery is independent from the participant's channel preferences. */
    record NotificationDeliveryPolicy(boolean accountSecurity, boolean moderation, boolean operations) {}
}
