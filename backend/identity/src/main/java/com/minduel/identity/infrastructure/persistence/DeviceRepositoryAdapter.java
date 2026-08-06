package com.minduel.identity.infrastructure.persistence;

import com.minduel.identity.domain.Device;
import com.minduel.identity.domain.DeviceRepository;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class DeviceRepositoryAdapter implements DeviceRepository {
    private final SpringDataDeviceRepository devices;

    DeviceRepositoryAdapter(SpringDataDeviceRepository devices) {
        this.devices = devices;
    }

    @Override
    @Transactional
    public Device register(Device device) {
        if (devices.existsById(device.id())) {
            throw new DataIntegrityViolationException("Device identifier already exists");
        }
        DeviceEntity entity = new DeviceEntity(
                device.id(),
                device.accountId(),
                device.displayName(),
                device.platform(),
                device.appVersion(),
                device.riskState(),
                device.createdAt(),
                device.lastSeenAt());
        return toDomain(devices.saveAndFlush(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Device> findOwnedDevice(UUID accountId, UUID deviceId) {
        return devices.findByIdAndAccountId(deviceId, accountId).map(DeviceRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Device> findActiveByAccountId(UUID accountId) {
        return devices.findByAccountIdAndRevokedAtIsNullOrderByLastSeenAtDesc(accountId).stream()
                .map(DeviceRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean recordSeen(UUID accountId, UUID deviceId, Instant seenAt, String appVersion) {
        return devices.recordSeenIfCurrent(accountId, deviceId, seenAt, appVersion) == 1;
    }

    @Override
    @Transactional
    public boolean revoke(UUID accountId, UUID deviceId, Instant revokedAt) {
        return devices.revokeIfActive(accountId, deviceId, revokedAt) == 1;
    }

    private static Device toDomain(DeviceEntity entity) {
        return new Device(
                Objects.requireNonNull(entity.getId(), "entity.id"),
                entity.getAccountId(),
                entity.getDisplayName(),
                entity.getPlatform(),
                entity.getAppVersion(),
                entity.getRiskState(),
                entity.getCreatedAt(),
                entity.getLastSeenAt(),
                Optional.ofNullable(entity.getRevokedAt()));
    }
}
