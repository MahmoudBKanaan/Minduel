package com.minduel.privacy.application;

import com.minduel.privacy.domain.DeletionTombstone;
import com.minduel.privacy.domain.DeletionTombstoneRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

/**
 * Reapplies active irreversible deletion tombstones after a database restore.
 *
 * <p>The restore environment must remain non-routable until this job returns a successful result
 * and post-restore integrity verification has consumed that result. Account hashes are never
 * logged or returned.
 */
public final class DeletionTombstoneReplayJob {
    private final DeletionTombstoneRepository tombstones;
    private final ReplayTarget target;
    private final Clock clock;

    public DeletionTombstoneReplayJob(DeletionTombstoneRepository tombstones, ReplayTarget target, Clock clock) {
        this.tombstones = Objects.requireNonNull(tombstones, "tombstones");
        this.target = Objects.requireNonNull(target, "target");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public ReplayResult replayAfterRestore(boolean restoreMode, boolean networkAccessDisabled) {
        if (!restoreMode || !networkAccessDisabled) {
            throw new IllegalStateException(
                    "Tombstone replay is permitted only in an isolated, non-routable restore environment");
        }
        Instant startedAt = clock.instant();
        int replayed = 0;
        for (DeletionTombstone tombstone : tombstones.findActiveAt(startedAt)) {
            ReplayOutcome outcome = target.reapply(tombstone.accountHash(), tombstone.sourceRequestId());
            if (outcome == null || !outcome.deletionSatisfied()) {
                throw new IllegalStateException("Deletion tombstone replay did not reach a verified state");
            }
            replayed++;
        }
        return new ReplayResult(startedAt, clock.instant(), replayed, true);
    }

    @FunctionalInterface
    public interface ReplayTarget {
        ReplayOutcome reapply(byte[] accountHash, java.util.UUID sourceRequestId);
    }

    public record ReplayOutcome(boolean deletionSatisfied) {}

    public record ReplayResult(Instant startedAt, Instant completedAt, int replayed, boolean passed) {
        public ReplayResult {
            Objects.requireNonNull(startedAt, "startedAt");
            Objects.requireNonNull(completedAt, "completedAt");
            if (replayed < 0 || !passed) {
                throw new IllegalArgumentException("Only successful replay results may unlock verification");
            }
        }
    }
}
