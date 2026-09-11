package com.minduel.battle.application.media;

import com.minduel.battle.observability.MediaQualityMetricService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.stereotype.Service;

/**
 * Media quality telemetry without media content (KB observability / privacy).
 *
 * <p>Records join time, RTT, jitter, packet loss, ICE candidate type and reconnect count. Never
 * stores audio payloads, samples, transcripts or room keys.
 */
@Service
public final class MediaQualityEventService {

    public enum IceCandidateType {
        HOST,
        SRFLX,
        PRFLX,
        RELAY,
        UNKNOWN
    }

    /**
     * Quality sample. Intentionally excludes any audio content, PCM, RTP payload or transcript
     * fields.
     */
    public record MediaQualitySample(
            UUID battleId,
            UUID accountId,
            Instant joinTime,
            Instant recordedAt,
            Integer rttMilliseconds,
            Double jitterMilliseconds,
            Double packetLossRatio,
            IceCandidateType iceCandidateType,
            int reconnectCount) {
        public MediaQualitySample {
            Objects.requireNonNull(battleId, "battleId");
            Objects.requireNonNull(accountId, "accountId");
            Objects.requireNonNull(joinTime, "joinTime");
            Objects.requireNonNull(recordedAt, "recordedAt");
            Objects.requireNonNull(iceCandidateType, "iceCandidateType");
            if (rttMilliseconds != null && rttMilliseconds < 0) {
                throw new IllegalArgumentException("rtt cannot be negative");
            }
            if (jitterMilliseconds != null && jitterMilliseconds < 0) {
                throw new IllegalArgumentException("jitter cannot be negative");
            }
            if (packetLossRatio != null && (packetLossRatio < 0.0 || packetLossRatio > 1.0)) {
                throw new IllegalArgumentException("packetLossRatio must be in 0.0..1.0");
            }
            if (reconnectCount < 0) {
                throw new IllegalArgumentException("reconnectCount cannot be negative");
            }
            if (recordedAt.isBefore(joinTime)) {
                throw new IllegalArgumentException("recordedAt cannot precede joinTime");
            }
        }
    }

    private final Clock clock;
    private final MediaQualityMetricService metrics;
    private final ConcurrentHashMap<UUID, List<MediaQualitySample>> byBattle = new ConcurrentHashMap<>();

    public MediaQualityEventService(Clock clock) {
        this(clock, new MediaQualityMetricService(new SimpleMeterRegistry()));
    }

    @org.springframework.beans.factory.annotation.Autowired
    public MediaQualityEventService(Clock clock, MediaQualityMetricService metrics) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.metrics = Objects.requireNonNull(metrics, "metrics");
    }

    public MediaQualityEventService() {
        this(Clock.systemUTC());
    }

    public MediaQualitySample record(MediaQualitySample sample) {
        Objects.requireNonNull(sample, "sample");
        assertNoAudioContentFields(sample);
        metrics.record(sample);
        byBattle.computeIfAbsent(sample.battleId(), id -> new CopyOnWriteArrayList<>())
                .add(sample);
        return sample;
    }

    public MediaQualitySample record(
            UUID battleId,
            UUID accountId,
            Instant joinTime,
            Integer rttMilliseconds,
            Double jitterMilliseconds,
            Double packetLossRatio,
            IceCandidateType iceCandidateType,
            int reconnectCount) {
        return record(new MediaQualitySample(
                battleId,
                accountId,
                joinTime,
                clock.instant(),
                rttMilliseconds,
                jitterMilliseconds,
                packetLossRatio,
                iceCandidateType,
                reconnectCount));
    }

    public List<MediaQualitySample> samplesForBattle(UUID battleId) {
        Objects.requireNonNull(battleId, "battleId");
        return List.copyOf(byBattle.getOrDefault(battleId, List.of()));
    }

    public void clearBattle(UUID battleId) {
        Objects.requireNonNull(battleId, "battleId");
        byBattle.remove(battleId);
    }

    /**
     * Reflective guard used by tests: the sample type must not expose audio payload field names.
     */
    static void assertNoAudioContentFields(MediaQualitySample sample) {
        for (var component : MediaQualitySample.class.getRecordComponents()) {
            String name = component.getName().toLowerCase(java.util.Locale.ROOT);
            if (name.contains("audio")
                    || name.contains("pcm")
                    || name.contains("payload")
                    || name.contains("transcript")
                    || name.contains("sample")
                    || name.contains("rtp")
                    || name.contains("waveform")) {
                throw new IllegalStateException("media quality must not carry audio content field: " + name);
            }
        }
        Objects.requireNonNull(sample);
    }

    public int totalSampleCount() {
        return byBattle.values().stream().mapToInt(List::size).sum();
    }

    public List<String> recordedMetricNames() {
        List<String> names = new ArrayList<>();
        names.add("joinTime");
        names.add("rttMilliseconds");
        names.add("jitterMilliseconds");
        names.add("packetLossRatio");
        names.add("iceCandidateType");
        names.add("reconnectCount");
        return List.copyOf(names);
    }
}
