package com.minduel.privacy.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.privacy.domain.DeletionTombstone;
import com.minduel.privacy.domain.DeletionTombstoneRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DeletionTombstoneReplayJobTest {
    private static final Instant NOW = Instant.parse("2026-07-26T12:00:00Z");

    @Test
    void replaysEveryActiveTombstoneBeforeUnlock() {
        FakeRepository repository = new FakeRepository(List.of(tombstone()));
        List<UUID> requests = new ArrayList<>();
        var job = new DeletionTombstoneReplayJob(
                repository,
                (hash, request) -> {
                    requests.add(request);
                    return new DeletionTombstoneReplayJob.ReplayOutcome(true);
                },
                Clock.fixed(NOW, ZoneOffset.UTC));
        var result = job.replayAfterRestore(true, true);
        assertEquals(1, result.replayed());
        assertTrue(result.passed());
        assertEquals(List.of(repository.rows.getFirst().sourceRequestId()), requests);
    }

    @Test
    void refusesRoutableOrNonRestoreExecutionAndFailsClosedOnUnverifiedDeletion() {
        var job = new DeletionTombstoneReplayJob(
                new FakeRepository(List.of(tombstone())),
                (hash, request) -> new DeletionTombstoneReplayJob.ReplayOutcome(false),
                Clock.fixed(NOW, ZoneOffset.UTC));
        assertThrows(IllegalStateException.class, () -> job.replayAfterRestore(false, true));
        assertThrows(IllegalStateException.class, () -> job.replayAfterRestore(true, false));
        assertThrows(IllegalStateException.class, () -> job.replayAfterRestore(true, true));
    }

    private static DeletionTombstone tombstone() {
        return new DeletionTombstone(
                UUID.randomUUID(), new byte[32], UUID.randomUUID(), NOW.minusSeconds(60), null, "account-deletion");
    }

    private static final class FakeRepository implements DeletionTombstoneRepository {
        private final List<DeletionTombstone> rows;

        private FakeRepository(List<DeletionTombstone> rows) {
            this.rows = rows;
        }

        public List<DeletionTombstone> findActiveAt(Instant at) {
            return rows;
        }

        public DeletionTombstone record(DeletionTombstone value) {
            throw new UnsupportedOperationException();
        }

        public Optional<DeletionTombstone> findById(UUID id) {
            return Optional.empty();
        }

        public Optional<DeletionTombstone> findByAccountHash(byte[] hash) {
            return Optional.empty();
        }

        public Optional<DeletionTombstone> findBySourceRequestId(UUID id) {
            return Optional.empty();
        }

        public List<DeletionTombstone> findExpiringOnOrBefore(Instant at) {
            return List.of();
        }

        public boolean assignExpiry(UUID id, Instant expiresAt) {
            return false;
        }
    }
}
