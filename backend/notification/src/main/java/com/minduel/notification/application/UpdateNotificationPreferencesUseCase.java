package com.minduel.notification.application;

public interface UpdateNotificationPreferencesUseCase {
    default UpdatedNotificationPreferencesResult update(
            PatchNotificationPreferencesCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Command and actor context required");
        }
        if (actor.accountId().isEmpty()) throw new AuthenticationFailureException();
        UpdatedNotificationPreferencesResult result = updateOwnedPreferencesIdempotently(command, actor);
        if (result == null
                || result.version() <= command.expectedVersion()
                || result.match() != command.match()
                || result.accountSecurity() != command.accountSecurity()
                || result.moderation() != command.moderation()
                || result.operations() != command.operations()
                || result.marketing() != command.marketing()) throw new StateConflictException();
        return result;
    }

    UpdatedNotificationPreferencesResult updateOwnedPreferencesIdempotently(
            PatchNotificationPreferencesCommand command, ActorContext actor);
}
