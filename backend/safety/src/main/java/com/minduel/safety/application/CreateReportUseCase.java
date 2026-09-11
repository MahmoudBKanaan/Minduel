package com.minduel.safety.application;

public interface CreateReportUseCase {
    default CreateReportResult create(CreateReportCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Command and actor context required");
        }
        if (actor.accountId().isEmpty()) throw new AuthenticationFailureException();
        if (actor.participantId().isEmpty()) throw new ObjectForbiddenException();
        if (actor.participantId().orElseThrow().equals(command.targetParticipantId())) {
            throw new IllegalArgumentException("A participant cannot report themselves");
        }
        CreateReportResult result = createForOwnedContextIdempotently(command, actor);
        if (result == null
                || result.reportId() == null
                || result.status() != CreateReportResult.Status.SUBMITTED
                || result.submittedAt() == null
                || (command.blockAlso() != (result.blockId() != null))) {
            throw new StateConflictException();
        }
        return result;
    }

    CreateReportResult createForOwnedContextIdempotently(CreateReportCommand command, ActorContext actor);
}
