package com.minduel.profile.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ContentBoundaryRepository {
    ContentBoundary create(ContentBoundary boundary);

    Optional<ContentBoundary> findByAccountAndCode(UUID accountId, String boundaryCode);

    List<ContentBoundary> findExcludedByAccount(UUID accountId);

    boolean updateExclusion(ContentBoundary expectedCurrent, boolean excluded);
}
