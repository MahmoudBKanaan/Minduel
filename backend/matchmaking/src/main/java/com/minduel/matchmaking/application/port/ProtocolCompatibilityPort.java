package com.minduel.matchmaking.application.port;

import java.util.Optional;

/**
 * Maps client protocolVersion to an approved partition protocol tier, or empty when incompatible.
 */
public interface ProtocolCompatibilityPort {
    /**
     * @param protocolVersion client-reported protocol version token
     * @return approved protocol tier for partition key construction, or empty if incompatible
     */
    Optional<String> resolveProtocolTier(String protocolVersion);
}
