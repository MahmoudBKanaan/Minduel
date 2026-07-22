package com.minduel.battle.application.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.media.MediaQualityEventService.IceCandidateType;
import com.minduel.battle.application.media.MediaQualityEventService.MediaQualitySample;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("1361 MediaQualityEventService")
final class MediaQualityEventServiceTest {
    private static final Instant T0 = Instant.parse("2026-07-26T16:00:00Z");
    private final MediaQualityEventService service =
            new MediaQualityEventService(Clock.fixed(T0.plusSeconds(5), ZoneOffset.UTC));

    @Test
    void recordsJoinRttJitterLossIceAndReconnectsWithoutAudioContent() {
        UUID battleId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        MediaQualitySample sample = service.record(
                battleId,
                accountId,
                T0,
                42,
                3.5,
                0.02,
                IceCandidateType.RELAY,
                1);

        assertEquals(battleId, sample.battleId());
        assertEquals(accountId, sample.accountId());
        assertEquals(T0, sample.joinTime());
        assertEquals(42, sample.rttMilliseconds());
        assertEquals(3.5, sample.jitterMilliseconds());
        assertEquals(0.02, sample.packetLossRatio());
        assertEquals(IceCandidateType.RELAY, sample.iceCandidateType());
        assertEquals(1, sample.reconnectCount());

        assertEquals(1, service.samplesForBattle(battleId).size());
        assertTrue(service.recordedMetricNames().contains("joinTime"));
        assertTrue(service.recordedMetricNames().contains("rttMilliseconds"));
        assertTrue(service.recordedMetricNames().contains("jitterMilliseconds"));
        assertTrue(service.recordedMetricNames().contains("packetLossRatio"));
        assertTrue(service.recordedMetricNames().contains("iceCandidateType"));
        assertTrue(service.recordedMetricNames().contains("reconnectCount"));
        assertFalse(service.recordedMetricNames().stream().anyMatch(n -> n.toLowerCase().contains("audio")));
    }

    @Test
    void rejectsInvalidMetrics() {
        UUID battleId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        assertThrows(
                IllegalArgumentException.class,
                () -> new MediaQualitySample(
                        battleId, accountId, T0, T0.plusSeconds(1), -1, 0.0, 0.0, IceCandidateType.HOST, 0));
        assertThrows(
                IllegalArgumentException.class,
                () -> new MediaQualitySample(
                        battleId, accountId, T0, T0.plusSeconds(1), 10, 0.0, 1.5, IceCandidateType.HOST, 0));
    }
}
