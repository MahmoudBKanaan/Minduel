package com.minduel.catalogue.application;

import java.util.List;
import java.util.UUID;

public record ListCompetitionsResult(List<Item> items, String nextCursor, ActivityBucket activityBucket) {
    public ListCompetitionsResult {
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
