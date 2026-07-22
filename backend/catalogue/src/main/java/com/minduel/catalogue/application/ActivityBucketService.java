package com.minduel.catalogue.application;

import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Coarse catalogue activity bands from raw concurrent/queue counts (KB privacy-preserving activity
 * signals). Maps counts to EMPTY / LOW / MEDIUM / HIGH and never exposes individual presence or
 * account identifiers.
 */
@Service
public class ActivityBucketService {
    /** Inclusive lower bound for LOW (above EMPTY). */
    public static final int LOW_MIN = 1;
    /** Inclusive lower bound for MEDIUM. */
    public static final int MEDIUM_MIN = 8;
    /** Inclusive lower bound for HIGH. */
    public static final int HIGH_MIN = 25;

    /**
     * Coarse activity band. Intentionally non-identifying — never derived from a single user's
     * presence flag.
     */
    public enum ActivityBucket {
        EMPTY,
        LOW,
        MEDIUM,
        HIGH
    }

    /**
     * Converts a non-negative concurrent count (e.g. open queue size or active battles for a
     * competition) into a safe public bucket.
     *
     * @param concurrentCount aggregate concurrent participants/battles; must not be a boolean
     *     presence bit for a single account
     */
    public ActivityBucket fromConcurrentCount(int concurrentCount) {
        if (concurrentCount < 0) {
            throw new IllegalArgumentException("concurrentCount must be nonnegative");
        }
        if (concurrentCount < LOW_MIN) {
            return ActivityBucket.EMPTY;
        }
        if (concurrentCount < MEDIUM_MIN) {
            return ActivityBucket.LOW;
        }
        if (concurrentCount < HIGH_MIN) {
            return ActivityBucket.MEDIUM;
        }
        return ActivityBucket.HIGH;
    }

    /**
     * Maps catalogue search page size or eligible-question pressure into the same band space without
     * accepting per-account presence.
     */
    public ActivityBucket fromAggregatePressure(int aggregateCount) {
        return fromConcurrentCount(aggregateCount);
    }

    /**
     * Compatibility mapping from legacy QUIET/MODERATE/ACTIVE labels used by list/get DTOs into the
     * normative EMPTY/LOW/MEDIUM/HIGH set.
     */
    public ActivityBucket fromLegacyBucket(String legacy) {
        Objects.requireNonNull(legacy, "legacy");
        return switch (legacy.strip().toUpperCase()) {
            case "QUIET", "EMPTY" -> ActivityBucket.EMPTY;
            case "LOW" -> ActivityBucket.LOW;
            case "MODERATE", "MEDIUM" -> ActivityBucket.MEDIUM;
            case "ACTIVE", "HIGH" -> ActivityBucket.HIGH;
            default -> throw new IllegalArgumentException("unknown legacy activity bucket: " + legacy);
        };
    }

    /** Ensures APIs never receive a raw presence boolean for a single account. */
    public ActivityBucket rejectIndividualPresence(Boolean individualPresent) {
        if (individualPresent != null) {
            throw new IllegalArgumentException(
                    "individual presence must not be used for activity buckets");
        }
        return ActivityBucket.EMPTY;
    }
}
