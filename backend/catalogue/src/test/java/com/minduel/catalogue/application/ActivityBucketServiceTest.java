package com.minduel.catalogue.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.minduel.catalogue.application.ActivityBucketService.ActivityBucket;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class ActivityBucketServiceTest {
    private ActivityBucketService service;

    @BeforeEach
    void setUp() {
        service = new ActivityBucketService();
    }

    @Test
    void mapsConcurrentCountsToEmptyLowMediumHigh() {
        assertEquals(ActivityBucket.EMPTY, service.fromConcurrentCount(0));
        assertEquals(ActivityBucket.LOW, service.fromConcurrentCount(1));
        assertEquals(ActivityBucket.LOW, service.fromConcurrentCount(7));
        assertEquals(ActivityBucket.MEDIUM, service.fromConcurrentCount(8));
        assertEquals(ActivityBucket.MEDIUM, service.fromConcurrentCount(24));
        assertEquals(ActivityBucket.HIGH, service.fromConcurrentCount(25));
        assertEquals(ActivityBucket.HIGH, service.fromConcurrentCount(10_000));
    }

    @Test
    void rejectsNegativeCountsAndIndividualPresence() {
        assertThrows(IllegalArgumentException.class, () -> service.fromConcurrentCount(-1));
        assertThrows(IllegalArgumentException.class, () -> service.rejectIndividualPresence(true));
        assertThrows(IllegalArgumentException.class, () -> service.rejectIndividualPresence(false));
        assertEquals(ActivityBucket.EMPTY, service.rejectIndividualPresence(null));
    }

    @Test
    void mapsLegacyBucketsWithoutExposingPresence() {
        assertEquals(ActivityBucket.EMPTY, service.fromLegacyBucket("QUIET"));
        assertEquals(ActivityBucket.MEDIUM, service.fromLegacyBucket("MODERATE"));
        assertEquals(ActivityBucket.HIGH, service.fromLegacyBucket("ACTIVE"));
        assertThrows(IllegalArgumentException.class, () -> service.fromLegacyBucket("ONLINE_NOW"));
    }
}
