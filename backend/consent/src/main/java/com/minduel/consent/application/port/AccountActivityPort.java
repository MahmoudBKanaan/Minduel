package com.minduel.consent.application.port;

import java.util.UUID;

/**
 * Read-side check whether an account is ACTIVE for live participation (identity status is
 * authoritative; consent only consumes the signal).
 */
public interface AccountActivityPort {
    boolean isActive(UUID accountId);
}
