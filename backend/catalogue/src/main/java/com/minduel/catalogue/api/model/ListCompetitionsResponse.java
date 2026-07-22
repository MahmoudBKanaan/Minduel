package com.minduel.catalogue.api.model;

import jakarta.annotation.Generated;
import java.util.List;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record ListCompetitionsResponse(List<Item> items, String nextCursor, ActivityBucket activityBucket) {
    public ListCompetitionsResponse {
        items = List.copyOf(items);
    }

    public record Item(
            UUID competitionId,
            UUID competitionVersionId,
            String title,
            String summary,
            String category,
            Difficulty difficulty,
            List<String> warnings) {
        public Item {
            warnings = List.copyOf(warnings);
        }
    }

    public enum Difficulty {
        BEGINNER,
        INTERMEDIATE,
        ADVANCED
    }

    public enum ActivityBucket {
        QUIET,
        MODERATE,
        ACTIVE
    }
}
