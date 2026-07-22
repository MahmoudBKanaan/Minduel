package com.minduel.battle.application;

public record GetHistoryQuery(String cursor, int limit, Language language) {
    public GetHistoryQuery {
        if (limit < 1 || limit > 100 || language == null || (cursor != null && cursor.length() > 512)) {
            throw new IllegalArgumentException("Valid history pagination and language required");
        }
    }

    public enum Language {
        en,
        ar
    }
}
