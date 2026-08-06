package com.minduel.notification.application;

public interface RegisterPushTokenUseCase {
    default RegisterPushTokenResult register(RegisterPushTokenCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Command and actor context required");
        }
        if (actor.accountId().isEmpty()) throw new AuthenticationFailureException();
        RegisterPushTokenResult result = registerForOwnedDeviceIdempotently(command, actor);
        if (result == null || !result.registered() || result.tokenId() == null) throw new StateConflictException();
        return result;
    }

    RegisterPushTokenResult registerForOwnedDeviceIdempotently(RegisterPushTokenCommand command, ActorContext actor);
}
