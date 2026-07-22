package com.minduel.identity.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Account lifecycle status (KB identity / safety). Terminal {@link #DELETED} cannot transition to any
 * other status (no reactivation).
 */
public enum AccountStatus {
    ACTIVE,
    RESTRICTED,
    SUSPENDED,
    BANNED,
    DELETION_PENDING,
    DELETED;

    public boolean isTerminal() {
        return this == DELETED;
    }

    public boolean allowsLiveInteraction() {
        return this == ACTIVE || this == RESTRICTED;
    }

    public boolean isModerationBlock() {
        return this == SUSPENDED || this == BANNED;
    }

    /**
     * Legal transitions from this status. {@link #DELETED} has an empty set (reactivation
     * prohibited).
     */
    public Set<AccountStatus> allowedTransitions() {
        return switch (this) {
            case ACTIVE -> EnumSet.of(RESTRICTED, SUSPENDED, BANNED, DELETION_PENDING);
            case RESTRICTED -> EnumSet.of(ACTIVE, SUSPENDED, BANNED, DELETION_PENDING);
            case SUSPENDED -> EnumSet.of(ACTIVE, RESTRICTED, BANNED, DELETION_PENDING);
            case BANNED -> EnumSet.of(DELETION_PENDING);
            case DELETION_PENDING -> EnumSet.of(DELETED, ACTIVE, RESTRICTED);
            case DELETED -> EnumSet.noneOf(AccountStatus.class);
        };
    }

    public boolean canTransitionTo(AccountStatus target) {
        if (target == null) {
            return false;
        }
        return allowedTransitions().contains(target);
    }
}
