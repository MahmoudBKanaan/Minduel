package com.minduel.profile.infrastructure.persistence;

import com.minduel.profile.domain.ContentBoundary;
import com.minduel.profile.domain.ContentBoundaryRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ContentBoundaryRepositoryAdapter implements ContentBoundaryRepository {
    private final SpringDataContentBoundaryRepository boundaries;

    ContentBoundaryRepositoryAdapter(SpringDataContentBoundaryRepository boundaries) {
        this.boundaries = boundaries;
    }

    @Override
    @Transactional
    public ContentBoundary create(ContentBoundary boundary) {
        ContentBoundaryEntity entity = new ContentBoundaryEntity(
                boundary.id(),
                boundary.accountId(),
                boundary.boundaryCode(),
                boundary.excluded(),
                boundary.updatedAt());
        return toDomain(boundaries.saveAndFlush(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ContentBoundary> findByAccountAndCode(UUID accountId, String boundaryCode) {
        return boundaries.findByAccountIdAndBoundaryCode(accountId, boundaryCode)
                .map(ContentBoundaryRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ContentBoundary> findExcludedByAccount(UUID accountId) {
        return boundaries.findByAccountIdAndExcludedTrueOrderByBoundaryCodeAsc(accountId).stream()
                .map(ContentBoundaryRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean updateExclusion(ContentBoundary expectedCurrent, boolean excluded) {
        return boundaries.updateExclusionIfCurrent(
                        expectedCurrent.id(),
                        expectedCurrent.accountId(),
                        expectedCurrent.updatedAt(),
                        excluded)
                == 1;
    }

    private static ContentBoundary toDomain(ContentBoundaryEntity entity) {
        return new ContentBoundary(
                entity.getId(),
                entity.getAccountId(),
                entity.getBoundaryCode(),
                entity.isExcluded(),
                entity.getUpdatedAt());
    }
}
