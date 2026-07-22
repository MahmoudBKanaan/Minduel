package com.minduel.battle.application;

import java.time.OffsetDateTime;

public interface IssueMediaGrantUseCase {
    default MediaGrantResult issue(GetMediaGrantCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Command and actor context required");
        }
        if (actor.accountId().isEmpty()) throw new AuthenticationFailureException();
        MediaGrantResult result = issueForOwnedActiveBattleAndSession(command, actor);
        if (result == null
                || result.serverUrl() == null
                || !"wss".equalsIgnoreCase(result.serverUrl().getScheme())
                || result.roomName() == null
                || result.roomName().isBlank()
                || result.participantToken() == null
                || result.participantToken().isBlank()
                || result.expiresAt() == null
                || !result.expiresAt().isAfter(OffsetDateTime.now())
                || result.e2eeEnvelope() == null
                || result.e2eeEnvelope().isBlank()
                || result.iceServers() == null
                || result.iceServers().isEmpty()) {
            throw new StateConflictException();
        }
        return result;
    }

    MediaGrantResult issueForOwnedActiveBattleAndSession(GetMediaGrantCommand command, ActorContext actor);
}
