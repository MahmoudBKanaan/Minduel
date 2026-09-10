package com.minduel.battle.infrastructure.livekit;

import com.minduel.battle.application.ConnectBattleParticipantUseCase;
import com.minduel.battle.application.media.LiveKitCredentialSource;
import com.minduel.battle.application.media.LiveKitWebhookPort;
import com.minduel.battle.application.media.MediaAccountEligibilityPort;
import com.minduel.battle.application.media.MediaBindingStore;
import com.minduel.battle.application.media.MediaGrantPolicy;
import com.minduel.battle.application.media.MediaLifecycleService;
import com.minduel.battle.observability.MediaJoinMetricService;
import com.minduel.battle.observability.MediaOperationalMetricService;
import io.livekit.server.WebhookReceiver;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;
import livekit.LivekitModels;
import livekit.LivekitWebhook;
import org.springframework.stereotype.Service;

/** Signature-verifies LiveKit callbacks and maps opaque identities back to authoritative battles. */
@Service
public final class LiveKitWebhookService implements LiveKitWebhookPort {
    private final LiveKitCredentialSource credentials;
    private final MediaBindingStore bindings;
    private final MediaAccountEligibilityPort eligibility;
    private final ConnectBattleParticipantUseCase connections;
    private final MediaLifecycleService lifecycle;
    private final MediaJoinMetricService joinMetrics;
    private final MediaOperationalMetricService operationalMetrics;
    private final Clock clock;

    public LiveKitWebhookService(
            LiveKitCredentialSource credentials,
            MediaBindingStore bindings,
            MediaAccountEligibilityPort eligibility,
            ConnectBattleParticipantUseCase connections,
            MediaLifecycleService lifecycle) {
        this(
                credentials,
                bindings,
                eligibility,
                connections,
                lifecycle,
                new MediaJoinMetricService(new SimpleMeterRegistry()),
                MediaOperationalMetricService.inMemory(),
                Clock.systemUTC());
    }

    @org.springframework.beans.factory.annotation.Autowired
    public LiveKitWebhookService(
            LiveKitCredentialSource credentials,
            MediaBindingStore bindings,
            MediaAccountEligibilityPort eligibility,
            ConnectBattleParticipantUseCase connections,
            MediaLifecycleService lifecycle,
            MediaJoinMetricService joinMetrics,
            MediaOperationalMetricService operationalMetrics,
            Clock clock) {
        this.credentials = Objects.requireNonNull(credentials, "credentials");
        this.bindings = Objects.requireNonNull(bindings, "bindings");
        this.eligibility = Objects.requireNonNull(eligibility, "eligibility");
        this.connections = Objects.requireNonNull(connections, "connections");
        this.lifecycle = Objects.requireNonNull(lifecycle, "lifecycle");
        this.joinMetrics = Objects.requireNonNull(joinMetrics, "joinMetrics");
        this.operationalMetrics = Objects.requireNonNull(operationalMetrics, "operationalMetrics");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public void accept(String body, String authorization) {
        receive(body, authorization);
    }

    public WebhookOutcome receive(String body, String authorization) {
        if (body == null || body.isBlank() || authorization == null || authorization.isBlank()) {
            throw new LiveKitWebhookPort.InvalidWebhookException();
        }
        LiveKitCredentialSource.LiveKitCredentials resolved = credentials.resolve();
        final LivekitWebhook.WebhookEvent event;
        try {
            event = new WebhookReceiver(resolved.apiKey(), resolved.apiSecret()).receive(body, authorization);
        } catch (RuntimeException invalid) {
            throw new LiveKitWebhookPort.InvalidWebhookException();
        }

        String eventType = event.getEvent();
        UUID eventId = stableEventId(event.getId(), body);
        return switch (eventType) {
            case "participant_joined", "track_published" -> participantPresent(event, eventId, eventType);
            case "participant_left" -> participantLeft(event, eventId);
            case "room_finished" -> roomFinished(event, eventId);
            default -> new WebhookOutcome(eventType, false);
        };
    }

    private WebhookOutcome participantPresent(LivekitWebhook.WebhookEvent event, UUID eventId, String eventType) {
        ResolvedParticipant resolved = resolveParticipant(event);
        if ("track_published".equals(eventType)
                && (!event.hasTrack() || event.getTrack().getType() != LivekitModels.TrackType.AUDIO)) {
            return new WebhookOutcome(eventType, false);
        }
        if (!eligibility.isEligibleForMedia(resolved.binding().accountId())) {
            lifecycle.onParticipantRemoved(
                    resolved.room().battleId(), resolved.binding().accountId(), MediaGrantPolicy.RevocationReason.BAN);
            return new WebhookOutcome(eventType, true);
        }
        connections.confirmMediaPresence(
                resolved.room().battleId(), resolved.binding().accountId(), eventId);
        if ("participant_joined".equals(eventType)) {
            long elapsed = Math.max(
                    0L,
                    Duration.between(resolved.room().createdAt(), clock.instant())
                            .toMillis());
            joinMetrics.record(
                    true,
                    elapsed,
                    com.minduel.battle.application.media.MediaQualityEventService.IceCandidateType.UNKNOWN);
        }
        return new WebhookOutcome(eventType, true);
    }

    private WebhookOutcome participantLeft(LivekitWebhook.WebhookEvent event, UUID eventId) {
        ResolvedParticipant resolved = resolveParticipant(event);
        connections.confirmMediaAbsence(
                resolved.room().battleId(), resolved.binding().accountId(), eventId);
        operationalMetrics.participantDisconnect("participant_left");
        return new WebhookOutcome(event.getEvent(), true);
    }

    private WebhookOutcome roomFinished(LivekitWebhook.WebhookEvent event, UUID eventId) {
        MediaBindingStore.RoomBinding room = resolveRoom(event);
        connections.confirmRoomFinished(room.battleId(), eventId);
        operationalMetrics.participantDisconnect("room_finished");
        return new WebhookOutcome(event.getEvent(), true);
    }

    private ResolvedParticipant resolveParticipant(LivekitWebhook.WebhookEvent event) {
        if (!event.hasParticipant()) {
            throw new LiveKitWebhookPort.InvalidWebhookException();
        }
        MediaBindingStore.RoomBinding room = resolveRoom(event);
        MediaBindingStore.ParticipantBinding participant = bindings.findParticipantByIdentity(
                        event.getParticipant().getIdentity())
                .filter(binding -> binding.battleId().equals(room.battleId()))
                .orElseThrow(LiveKitWebhookPort.InvalidWebhookException::new);
        return new ResolvedParticipant(room, participant);
    }

    private MediaBindingStore.RoomBinding resolveRoom(LivekitWebhook.WebhookEvent event) {
        if (!event.hasRoom()) {
            throw new LiveKitWebhookPort.InvalidWebhookException();
        }
        return bindings.findRoomByName(event.getRoom().getName())
                .orElseThrow(LiveKitWebhookPort.InvalidWebhookException::new);
    }

    private static UUID stableEventId(String supplied, String body) {
        String source = supplied == null || supplied.isBlank() ? body : supplied;
        return UUID.nameUUIDFromBytes(source.getBytes(StandardCharsets.UTF_8));
    }

    public record WebhookOutcome(String eventType, boolean applied) {}

    private record ResolvedParticipant(
            MediaBindingStore.RoomBinding room, MediaBindingStore.ParticipantBinding binding) {}

    /** @deprecated use {@link LiveKitWebhookPort.InvalidWebhookException} */
    @Deprecated
    public static final class InvalidWebhookException extends LiveKitWebhookPort.InvalidWebhookException {
        private static final long serialVersionUID = 1L;
    }
}
