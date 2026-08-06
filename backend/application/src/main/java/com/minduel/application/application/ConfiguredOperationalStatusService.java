package com.minduel.application.application;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Authoritative status response backed by the active server configuration. */
@Service
public final class ConfiguredOperationalStatusService implements GetOperationalStatusUseCase {
    private final String minimumProtocolVersion;
    private final boolean maintenanceMode;
    private final Clock clock;

    @Autowired
    public ConfiguredOperationalStatusService(
            @Value("${minduel.protocol.minimum-version:1}") String minimumProtocolVersion,
            @Value("${minduel.status.maintenance-mode:false}") boolean maintenanceMode) {
        this(minimumProtocolVersion, maintenanceMode, Clock.systemUTC());
    }

    ConfiguredOperationalStatusService(
            String minimumProtocolVersion, boolean maintenanceMode, Clock clock) {
        if (minimumProtocolVersion == null || minimumProtocolVersion.isBlank()) {
            throw new IllegalArgumentException("minimum protocol version is required");
        }
        this.minimumProtocolVersion = minimumProtocolVersion;
        this.maintenanceMode = maintenanceMode;
        this.clock = clock;
    }

    @Override
    public OperationalStatusResult getCurrentStatus(
            GetOperationalStatusQuery query, ActorContext actor) {
        return new OperationalStatusResult(
                maintenanceMode,
                List.of(),
                minimumProtocolVersion,
                OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC),
                maintenanceMode ? "status.maintenance" : "status.operational");
    }
}
