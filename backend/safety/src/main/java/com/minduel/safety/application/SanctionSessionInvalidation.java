package com.minduel.safety.application;

import com.minduel.safety.domain.ModerationAction.Type;
import java.util.Objects;
import java.util.UUID;

/**
 * Plans session, queue, WebSocket and media invalidation for significant sanctions (KB BR-052 /
 * §15 enforcement).
 *
 * <p>Does not itself talk to Redis/LiveKit; adapters execute the planned effects via
 * {@link ModeratorAuthorityPort#revokeAccessWhereNecessary}.
 */
public final class SanctionSessionInvalidation {
    /**
     * Concrete side-effects required after a sanction is recorded.
     *
     * @param invalidateSessions drop/refresh auth sessions and cached tokens
     * @param removeFromQueues cancel random and competition queue entries
     * @param disconnectWebSocket terminate live control WebSocket sessions
     * @param revokeMediaGrants expire LiveKit/media grants for the account
     * @param persistentBanFlag account must not re-enter until lifted (ban/suspension)
     */
    public record Effects(
            boolean invalidateSessions,
            boolean removeFromQueues,
            boolean disconnectWebSocket,
            boolean revokeMediaGrants,
            boolean persistentBanFlag) {
        public static Effects none() {
            return new Effects(false, false, false, false, false);
        }

        public boolean any() {
            return invalidateSessions
                    || removeFromQueues
                    || disconnectWebSocket
                    || revokeMediaGrants
                    || persistentBanFlag;
        }
    }

    public record AppliedEffects(UUID targetAccountId, Type actionType, Effects effects) {
        public AppliedEffects {
            Objects.requireNonNull(targetAccountId, "targetAccountId");
            Objects.requireNonNull(actionType, "actionType");
            Objects.requireNonNull(effects, "effects");
        }
    }

    private SanctionSessionInvalidation() {}

    /** Maps moderation action type to required access revocation effects. */
    public static Effects plan(Type actionType) {
        Objects.requireNonNull(actionType, "actionType");
        return switch (actionType) {
            case INFORMATION, WARNING -> Effects.none();
            case RESTRICTION ->
                new Effects(
                        /* sessions */ false,
                        /* queues */ true,
                        /* websocket */ false,
                        /* media */ false,
                        /* ban flag */ false);
            case SUSPENSION -> new Effects(true, true, true, true, true);
            case PERMANENT_BAN -> new Effects(true, true, true, true, true);
        };
    }

    public static AppliedEffects applyPlan(UUID targetAccountId, Type actionType) {
        return new AppliedEffects(targetAccountId, actionType, plan(actionType));
    }
}
