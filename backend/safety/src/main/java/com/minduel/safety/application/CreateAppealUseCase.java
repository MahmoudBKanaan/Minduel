package com.minduel.safety.application;

public interface CreateAppealUseCase {
    default CreateAppealResult create(CreateAppealCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Command and actor context required");
        }
        if (actor.accountId().isEmpty()) throw new AuthenticationFailureException();
        CreateAppealResult result = createForOwnedAppealableActionIdempotently(command, actor);
        if (result == null
                || result.appealId() == null
                || result.status() != CreateAppealResult.Status.SUBMITTED
                || result.submittedAt() == null) throw new StateConflictException();
        return result;
    }

    CreateAppealResult createForOwnedAppealableActionIdempotently(CreateAppealCommand command, ActorContext actor);
}
