package com.minduel.identity.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeviceRepository {
    Device register(Device device);

    Optional<Device> findOwnedDevice(UUID accountId, UUID deviceId);

    List<Device> findActiveByAccountId(UUID accountId);

    boolean recordSeen(UUID accountId, UUID deviceId, Instant seenAt, String appVersion);

    boolean revoke(UUID accountId, UUID deviceId, Instant revokedAt);
}
