package com.minduel.notification.application;

public interface DeletePushTokenUseCase {
    default DeletePushTokenResult delete(DeletePushTokenCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Command and actor context required");
        }
        if (actor.accountId().isEmpty()) throw new AuthenticationFailureException();
        DeletePushTokenResult result = deleteOwnedTokenIdempotently(command, actor);
        if (result == null) throw new StateConflictException();
        return result;
    }

    DeletePushTokenResult deleteOwnedTokenIdempotently(DeletePushTokenCommand command, ActorContext actor);
}
