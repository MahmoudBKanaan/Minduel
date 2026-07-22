package com.minduel.battle.application.media;

import java.time.Duration;

/**
 * Minduel media grant security policy (KB §24 / NFR media grants).
 *
 * <p>Grant lifetime is 120 seconds. Exactly one active grant nonce is permitted per account+battle.
 * Grants are revoked on ban, deletion, leave or battle termination.
 */
public final class MediaGrantPolicy {
    public static final Duration GRANT_LIFETIME = Duration.ofSeconds(120);
    public static final Duration TURN_CREDENTIAL_TTL = Duration.ofSeconds(300);
    public static final int MAX_ACTIVE_NONCES_PER_ACCOUNT_BATTLE = 1;

    public enum RevocationReason {
        BAN,
        DELETION,
        LEAVE,
        BATTLE_TERMINATION,
        SUPERSEDED,
        EXPIRED
    }

    private MediaGrantPolicy() {}
}
