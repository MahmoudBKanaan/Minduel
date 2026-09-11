package com.minduel.common.feature;

import java.util.Objects;

/**
 * Safe effect of activating a kill switch at each live lifecycle boundary. Durable state is never
 * discarded by a switch transition.
 */
public final class KillSwitchLifecyclePolicy {
    public enum Stage {
        QUEUE,
        RESERVATION,
        ACTIVE_BATTLE,
        FINALISATION,
        RECONCILIATION
    }

    public enum Disposition {
        BLOCK_NEW_WORK,
        RELEASE_RESERVATION_SAFELY,
        PRESERVE_ACTIVE_WORK,
        PAUSE_OR_TERMINATE_SAFELY,
        COMPLETE_FINAL_RESULT,
        QUEUE_DURABLE_PENDING,
        HOLD_RECONCILIATION,
        SERVE_SAFE_FALLBACK,
        SUPPRESS_OPTIONAL_OUTPUT
    }

    public Disposition disposition(KillSwitch killSwitch, Stage stage) {
        Objects.requireNonNull(killSwitch, "killSwitch");
        Objects.requireNonNull(stage, "stage");
        return switch (killSwitch) {
            case RANDOM_MATCHING, COMPETITION_QUEUES ->
                stage == Stage.QUEUE ? Disposition.BLOCK_NEW_WORK : Disposition.PRESERVE_ACTIVE_WORK;
            case NEW_BATTLES ->
                switch (stage) {
                    case QUEUE -> Disposition.BLOCK_NEW_WORK;
                    case RESERVATION -> Disposition.RELEASE_RESERVATION_SAFELY;
                    default -> Disposition.PRESERVE_ACTIVE_WORK;
                };
            case MEDIA_GRANTS ->
                stage == Stage.ACTIVE_BATTLE ? Disposition.PRESERVE_ACTIVE_WORK : Disposition.BLOCK_NEW_WORK;
            case PEER_SCORING ->
                stage == Stage.ACTIVE_BATTLE ? Disposition.PAUSE_OR_TERMINATE_SAFELY : Disposition.PRESERVE_ACTIVE_WORK;
            case PROGRESSION ->
                switch (stage) {
                    case FINALISATION -> Disposition.QUEUE_DURABLE_PENDING;
                    case RECONCILIATION -> Disposition.HOLD_RECONCILIATION;
                    default -> Disposition.PRESERVE_ACTIVE_WORK;
                };
            case CATALOGUE -> Disposition.SERVE_SAFE_FALLBACK;
            case OPTIONAL_ANALYTICS -> Disposition.SUPPRESS_OPTIONAL_OUTPUT;
            case MAINTENANCE_MODE ->
                switch (stage) {
                    case QUEUE -> Disposition.BLOCK_NEW_WORK;
                    case RESERVATION -> Disposition.RELEASE_RESERVATION_SAFELY;
                    case FINALISATION -> Disposition.COMPLETE_FINAL_RESULT;
                    default -> Disposition.PRESERVE_ACTIVE_WORK;
                };
        };
    }
}
