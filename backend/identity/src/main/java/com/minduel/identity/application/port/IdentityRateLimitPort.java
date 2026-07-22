package com.minduel.identity.application.port;

/** Rate limits for magic-link request abuse (IP and email scopes). */
public interface IdentityRateLimitPort {
    /**
     * @return true when the request is allowed; false when limited (caller still returns accepted
     *     shape to prevent enumeration)
     */
    boolean tryAcquireEmailAndIp(String emailLookupKey, String ipAddress);
}
