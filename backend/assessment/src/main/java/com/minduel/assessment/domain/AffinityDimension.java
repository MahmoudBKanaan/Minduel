package com.minduel.assessment.domain;

import java.util.Objects;

/** One versioned, non-diagnostic Affinity Vector dimension definition. */
public record AffinityDimension(
        short id,
        String stableKey,
        String groupKey,
        String lowPoleKey,
        String highPoleKey,
        int version) {
    public AffinityDimension {
        if (id < 1 || id > 32) {
            throw new IllegalArgumentException("id must be between 1 and 32");
        }
        stableKey = requiredKey(stableKey, 80, "stableKey");
        groupKey = requiredKey(groupKey, 40, "groupKey");
        lowPoleKey = requiredKey(lowPoleKey, 120, "lowPoleKey");
        highPoleKey = requiredKey(highPoleKey, 120, "highPoleKey");
        if (version < 1) {
            throw new IllegalArgumentException("version must be positive");
        }
    }

    private static String requiredKey(String value, int maximumLength, String name) {
        String key = Objects.requireNonNull(value, name).trim();
        if (key.isEmpty() || key.length() > maximumLength) {
            throw new IllegalArgumentException(name + " has an invalid length");
        }
        return key;
    }
}
