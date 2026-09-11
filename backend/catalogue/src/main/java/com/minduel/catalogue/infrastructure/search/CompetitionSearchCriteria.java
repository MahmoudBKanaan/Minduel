package com.minduel.catalogue.infrastructure.search;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Parameterised competition search criteria. Sort fields are allow-listed enums only — never raw
 * user SQL fragments.
 */
public record CompetitionSearchCriteria(
        String language,
        String query,
        String difficulty,
        List<String> warningsExcluded,
        SortField sort,
        SortDirection direction,
        int limit,
        UUID afterVersionId) {

    public static final int MAX_QUERY_LENGTH = 100;
    public static final int MAX_LIMIT = 100;

    public enum SortField {
        RELEVANCE,
        TITLE,
        ACTIVATED_AT
    }

    public enum SortDirection {
        ASC,
        DESC
    }

    public CompetitionSearchCriteria {
        Objects.requireNonNull(language, "language");
        language = language.strip().toLowerCase(Locale.ROOT);
        if (!language.equals("en") && !language.equals("ar")) {
            throw new IllegalArgumentException("language must be en or ar");
        }
        if (query != null) {
            query = query.strip();
            if (query.isEmpty()) {
                query = null;
            } else if (query.codePointCount(0, query.length()) > MAX_QUERY_LENGTH) {
                throw new IllegalArgumentException("query exceeds maximum length");
            }
        }
        if (difficulty != null) {
            difficulty = difficulty.strip();
            if (difficulty.isEmpty()) {
                difficulty = null;
            } else if (difficulty.length() > 20) {
                throw new IllegalArgumentException("difficulty is invalid");
            }
        }
        warningsExcluded = warningsExcluded == null
                ? List.of()
                : warningsExcluded.stream()
                        .filter(Objects::nonNull)
                        .map(String::strip)
                        .filter(s -> !s.isEmpty())
                        .toList();
        if (warningsExcluded.size() > 20) {
            throw new IllegalArgumentException("too many excluded warnings");
        }
        sort = sort == null ? SortField.RELEVANCE : sort;
        direction = direction == null ? SortDirection.DESC : direction;
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("limit must be between 1 and " + MAX_LIMIT);
        }
    }

    @Override
    public List<String> warningsExcluded() {
        return List.copyOf(warningsExcluded);
    }

    public Set<String> excludedWarningSet() {
        return Set.copyOf(
                warningsExcluded.stream().map(w -> w.toLowerCase(Locale.ROOT)).toList());
    }
}
