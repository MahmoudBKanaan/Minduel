package com.minduel.battle.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import org.junit.jupiter.api.Test;

final class MediaOperationalMetricServiceTest {
    @Test
    void exposesEveryPhaseEightLifecycleMetricWithBoundedLabels() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        MediaOperationalMetricService service = new MediaOperationalMetricService(registry);
        service.grantIssuance("success");
        service.roomCreation("success");
        service.participantDisconnect("participant_left");
        service.roomCleanup("success");
        service.sessionDuration(Duration.ofMinutes(4));
        service.activeRooms(2);

        assertEquals(
                1.0,
                registry.get(MediaOperationalMetricService.GRANT_ISSUANCE)
                        .counter()
                        .count());
        assertEquals(
                1.0,
                registry.get(MediaOperationalMetricService.ROOM_CREATION)
                        .counter()
                        .count());
        assertEquals(
                1.0,
                registry.get(MediaOperationalMetricService.PARTICIPANT_DISCONNECT)
                        .counter()
                        .count());
        assertEquals(
                1.0,
                registry.get(MediaOperationalMetricService.ROOM_CLEANUP)
                        .counter()
                        .count());
        assertEquals(
                1L,
                registry.get(MediaOperationalMetricService.SESSION_DURATION)
                        .timer()
                        .count());
        assertEquals(
                2.0,
                registry.get(MediaOperationalMetricService.ACTIVE_ROOMS).gauge().value());
    }
}
