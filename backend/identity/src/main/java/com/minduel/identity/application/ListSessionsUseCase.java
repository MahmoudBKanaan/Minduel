package com.minduel.identity.application;

import com.minduel.identity.domain.Device;
import com.minduel.identity.domain.DeviceRepository;
import com.minduel.identity.domain.Session;
import com.minduel.identity.domain.SessionRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Returns minimised device session projections for the authenticated account only (no tokens or
 * private device material).
 */
@Service
public class ListSessionsUseCase {
    private final SessionRepository sessions;
    private final DeviceRepository devices;
    private final Clock clock;
    private final CurrentSessionResolver currentSessionResolver;

    public ListSessionsUseCase(
            SessionRepository sessions,
            DeviceRepository devices,
            Clock clock,
            CurrentSessionResolver currentSessionResolver) {
        this.sessions = Objects.requireNonNull(sessions);
        this.devices = Objects.requireNonNull(devices);
        this.clock = Objects.requireNonNull(clock);
        this.currentSessionResolver = Objects.requireNonNull(currentSessionResolver);
    }

    public ListSessionsResult list(ListSessionsQuery query, ActorContext actorContext) {
        if (query == null || actorContext == null || actorContext.correlationId() == null) {
            throw new IllegalArgumentException("List-sessions query and actor context are required");
        }
        if (actorContext.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        return listOwned(query, actorContext);
    }

    @Transactional(readOnly = true)
    public ListSessionsResult listOwned(ListSessionsQuery query, ActorContext actorContext) {
        UUID accountId = actorContext.accountId().orElseThrow(AuthenticationFailureException::new);
        Instant now = clock.instant();
        Optional<UUID> currentSessionId = currentSessionResolver.currentSessionId(actorContext);

        List<Session> active = sessions.findActiveByAccount(accountId, now);
        List<ListSessionsResult.Session> projections = new ArrayList<>();
        for (Session session : active) {
            if (!session.isBoundToAccount(accountId)) {
                continue;
            }
            Optional<Device> device = devices.findOwnedDevice(accountId, session.deviceId());
            String deviceName = device.map(Device::displayName).orElse("device");
            Instant lastSeen = device.map(Device::lastSeenAt).orElse(session.issuedAt());
            ListSessionsResult.RiskState risk = device
                    .map(d -> mapRisk(d.riskState()))
                    .orElse(ListSessionsResult.RiskState.NORMAL);
            boolean current = currentSessionId.map(id -> id.equals(session.id())).orElse(false);
            projections.add(new ListSessionsResult.Session(
                    session.id(),
                    minimiseDeviceName(deviceName),
                    session.issuedAt(),
                    lastSeen,
                    current,
                    risk));
        }
        projections.sort(Comparator.comparing(ListSessionsResult.Session::createdAt).reversed());
        return new ListSessionsResult(projections);
    }

    private static String minimiseDeviceName(String name) {
        String trimmed = name == null ? "device" : name.strip();
        if (trimmed.length() > 64) {
            return trimmed.substring(0, 64);
        }
        return trimmed.isEmpty() ? "device" : trimmed;
    }

    private static ListSessionsResult.RiskState mapRisk(String riskState) {
        if (riskState == null) {
            return ListSessionsResult.RiskState.NORMAL;
        }
        return switch (riskState.toUpperCase()) {
            case "HIGH" -> ListSessionsResult.RiskState.HIGH;
            case "ELEVATED" -> ListSessionsResult.RiskState.ELEVATED;
            default -> ListSessionsResult.RiskState.NORMAL;
        };
    }

    @FunctionalInterface
    public interface CurrentSessionResolver {
        Optional<UUID> currentSessionId(ActorContext actorContext);
    }
}
