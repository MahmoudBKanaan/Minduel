package com.minduel.safety.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AppealRepository {
    Appeal submit(Appeal appeal);

    Optional<Appeal> findById(UUID id);

    List<Appeal> findActionAppeals(UUID moderationActionId);

    List<Appeal> findAppellantAppeals(UUID appellantAccountId);

    List<Appeal> findReviewQueue(String state);

    boolean decide(
            UUID appealId, String expectedState, String nextState,
            UUID reviewerId, Instant decidedAt, String decision);
}
