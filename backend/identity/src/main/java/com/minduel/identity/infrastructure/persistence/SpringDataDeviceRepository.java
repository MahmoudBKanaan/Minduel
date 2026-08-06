package com.minduel.identity.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal persistence mechanism; domain callers use DeviceRepository. */
interface SpringDataDeviceRepository extends Repository<DeviceEntity, UUID> {
    boolean existsById(UUID id);

    DeviceEntity saveAndFlush(DeviceEntity device);

    Optional<DeviceEntity> findByIdAndAccountId(UUID id, UUID accountId);

    List<DeviceEntity> findByAccountIdAndRevokedAtIsNullOrderByLastSeenAtDesc(UUID accountId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update DeviceEntity device
               set device.lastSeenAt = :seenAt, device.appVersion = :appVersion
             where device.id = :deviceId
               and device.accountId = :accountId
               and device.revokedAt is null
               and device.lastSeenAt <= :seenAt
            """)
    int recordSeenIfCurrent(
            @Param("accountId") UUID accountId,
            @Param("deviceId") UUID deviceId,
            @Param("seenAt") Instant seenAt,
            @Param("appVersion") String appVersion);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update DeviceEntity device
               set device.revokedAt = :revokedAt
             where device.id = :deviceId
               and device.accountId = :accountId
               and device.revokedAt is null
               and device.createdAt <= :revokedAt
            """)
    int revokeIfActive(
            @Param("accountId") UUID accountId,
            @Param("deviceId") UUID deviceId,
            @Param("revokedAt") Instant revokedAt);
}
