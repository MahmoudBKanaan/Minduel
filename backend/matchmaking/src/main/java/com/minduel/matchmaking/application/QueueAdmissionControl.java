package com.minduel.matchmaking.application;

import com.minduel.matchmaking.application.port.MatchmakingKillSwitchPort;
import com.minduel.matchmaking.application.port.QueueDepthPort;
import com.minduel.matchmaking.domain.QueueMode;
import com.minduel.matchmaking.domain.QueuePartition;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Admission control for <em>new</em> queue joins only (KB §18.1–§18.2, D-031).
 *
 * <p>Applies partition and global caps and matchmaking kill switches. Does not gate existing
 * battles, media for active rooms, block/report, account security or other safety operations —
 * those paths must never call this type.
 */
@Service
public class QueueAdmissionControl {
    public static final long DEFAULT_GLOBAL_CAP = 50_000L;
    public static final long DEFAULT_PARTITION_CAP = 5_000L;

    public enum Decision {
        ADMITTED,
        REJECTED_GLOBAL_CAP,
        REJECTED_PARTITION_CAP,
        REJECTED_KILL_SWITCH
    }

    public record AdmissionResult(Decision decision, String publicReasonCode) {
        public AdmissionResult {
            Objects.requireNonNull(decision, "decision");
            Objects.requireNonNull(publicReasonCode, "publicReasonCode");
        }

        public boolean admitted() {
            return decision == Decision.ADMITTED;
        }

        public static AdmissionResult admit() {
            return new AdmissionResult(Decision.ADMITTED, "ADMITTED");
        }

        public static AdmissionResult reject(Decision decision, String publicReasonCode) {
            if (decision == Decision.ADMITTED) {
                throw new IllegalArgumentException("use admit() for ADMITTED");
            }
            return new AdmissionResult(decision, publicReasonCode);
        }
    }

    private final QueueDepthPort depths;
    private final MatchmakingKillSwitchPort killSwitches;
    private final long globalCap;
    private final long partitionCap;

    @org.springframework.beans.factory.annotation.Autowired
    public QueueAdmissionControl(QueueDepthPort depths, MatchmakingKillSwitchPort killSwitches) {
        this(depths, killSwitches, DEFAULT_GLOBAL_CAP, DEFAULT_PARTITION_CAP);
    }

    public QueueAdmissionControl(
            QueueDepthPort depths, MatchmakingKillSwitchPort killSwitches, long globalCap, long partitionCap) {
        this.depths = Objects.requireNonNull(depths, "depths");
        this.killSwitches = Objects.requireNonNull(killSwitches, "killSwitches");
        if (globalCap < 1 || partitionCap < 1) {
            throw new IllegalArgumentException("caps must be positive");
        }
        if (partitionCap > globalCap) {
            throw new IllegalArgumentException("partitionCap must not exceed globalCap");
        }
        this.globalCap = globalCap;
        this.partitionCap = partitionCap;
    }

    /**
     * Evaluates whether a new join into {@code partition} may proceed. Safe for concurrent callers;
     * depth checks are approximate under race (final membership still server-authoritative).
     */
    public AdmissionResult evaluateNewJoin(QueuePartition partition) {
        Objects.requireNonNull(partition, "partition");
        return evaluateNewJoin(partition.mode(), partition.key());
    }

    public AdmissionResult evaluateNewJoin(QueueMode mode, String partitionKey) {
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(partitionKey, "partitionKey");
        if (partitionKey.isBlank()) {
            throw new IllegalArgumentException("partitionKey is blank");
        }

        if (mode == QueueMode.RANDOM && killSwitches.isRandomMatchDisabled()) {
            return AdmissionResult.reject(Decision.REJECTED_KILL_SWITCH, "MATCHMAKING_DISABLED");
        }
        if (mode == QueueMode.COMPETITION && killSwitches.isCompetitionQueueDisabled()) {
            return AdmissionResult.reject(Decision.REJECTED_KILL_SWITCH, "MATCHMAKING_DISABLED");
        }

        long global = depths.globalQueueDepth();
        if (global >= globalCap) {
            // Intentionally vague — no numeric thresholds in public code (FR-054).
            return AdmissionResult.reject(Decision.REJECTED_GLOBAL_CAP, "TEMPORARILY_RESTRICTED");
        }

        long partitionDepth = depths.partitionDepth(partitionKey);
        if (partitionDepth >= partitionCap) {
            return AdmissionResult.reject(Decision.REJECTED_PARTITION_CAP, "TEMPORARILY_RESTRICTED");
        }

        return AdmissionResult.admit();
    }

    public long globalCap() {
        return globalCap;
    }

    public long partitionCap() {
        return partitionCap;
    }
}
