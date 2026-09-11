package com.minduel.assessment.infrastructure.persistence;

import com.minduel.assessment.domain.AssessmentItemLocalisation;
import com.minduel.assessment.domain.AssessmentItemLocalisationRepository;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Repository;

/** Bounded cache for immutable, published assessment copy. New publications use new item IDs. */
@Primary
@Repository
public class CachingAssessmentItemLocalisationRepository implements AssessmentItemLocalisationRepository {
    private static final int MAX_ENTRIES = 4096;

    private final AssessmentItemLocalisationRepositoryAdapter delegate;
    private final ConcurrentMap<CacheKey, AssessmentItemLocalisation> cache = new ConcurrentHashMap<>();

    CachingAssessmentItemLocalisationRepository(AssessmentItemLocalisationRepositoryAdapter delegate) {
        this.delegate = delegate;
    }

    @Override
    public AssessmentItemLocalisation create(AssessmentItemLocalisation localisation) {
        AssessmentItemLocalisation saved = delegate.create(localisation);
        put(saved);
        return saved;
    }

    @Override
    public Optional<AssessmentItemLocalisation> findByItemAndLanguage(UUID assessmentItemId, String language) {
        CacheKey key = new CacheKey(assessmentItemId, language);
        AssessmentItemLocalisation cached = cache.get(key);
        if (cached != null) return Optional.of(cached);
        Optional<AssessmentItemLocalisation> loaded = delegate.findByItemAndLanguage(assessmentItemId, language);
        loaded.ifPresent(this::put);
        return loaded;
    }

    @Override
    public List<AssessmentItemLocalisation> findByItemsAndLanguage(List<UUID> assessmentItemIds, String language) {
        if (assessmentItemIds.isEmpty()) return List.of();
        List<UUID> missing = assessmentItemIds.stream()
                .filter(id -> !cache.containsKey(new CacheKey(id, language)))
                .toList();
        if (!missing.isEmpty()) delegate.findByItemsAndLanguage(missing, language).forEach(this::put);
        return assessmentItemIds.stream()
                .map(id -> cache.get(new CacheKey(id, language)))
                .filter(Objects::nonNull)
                .toList();
    }

    @Override
    public List<AssessmentItemLocalisation> findByItem(UUID assessmentItemId) {
        List<AssessmentItemLocalisation> loaded = delegate.findByItem(assessmentItemId);
        loaded.forEach(this::put);
        return loaded;
    }

    private void put(AssessmentItemLocalisation localisation) {
        if (cache.size() >= MAX_ENTRIES) cache.clear();
        cache.put(new CacheKey(localisation.assessmentItemId(), localisation.language()), localisation);
    }

    private record CacheKey(UUID itemId, String language) {}
}
