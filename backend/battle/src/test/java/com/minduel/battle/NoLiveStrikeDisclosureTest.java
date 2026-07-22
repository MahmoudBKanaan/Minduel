package com.minduel.battle;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.fail;

import com.minduel.battle.api.model.GetBattleSnapshotResponse;
import com.minduel.battle.api.ws.event.AnswerCompletedEvent;
import com.minduel.battle.api.ws.event.AnswerTurnStartedEvent;
import com.minduel.battle.api.ws.event.BattleTerminatedEvent;
import com.minduel.battle.api.ws.event.BothScoresLockedEvent;
import com.minduel.battle.api.ws.event.CompetitionOptionsEvent;
import com.minduel.battle.api.ws.event.CompetitionSelectedEvent;
import com.minduel.battle.api.ws.event.ExperienceUpdatedEvent;
import com.minduel.battle.api.ws.event.FairnessResponseAcceptedEvent;
import com.minduel.battle.api.ws.event.MatchFoundEvent;
import com.minduel.battle.api.ws.event.MatchReleasedEvent;
import com.minduel.battle.api.ws.event.MediaGrantReadyEvent;
import com.minduel.battle.api.ws.event.ParticipantFairnessResponseAcceptedProjectionMapper;
import com.minduel.battle.api.ws.event.ParticipantStateSnapshotProjectionMapper;
import com.minduel.battle.api.ws.event.PeerScoreAcceptedEvent;
import com.minduel.battle.api.ws.event.QueueJoinedEvent;
import com.minduel.battle.api.ws.event.RoundCompletedEvent;
import com.minduel.battle.api.ws.event.RoundDiscussionStartedEvent;
import com.minduel.battle.api.ws.event.RoundStartedEvent;
import com.minduel.battle.api.ws.event.ScoresRevealedEvent;
import com.minduel.battle.api.ws.event.StateSnapshotEvent;
import com.minduel.battle.application.BattleProjectionService;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Ticket 1316: serialise every active REST snapshot, live WebSocket event, notification event, log
 * model and analytics event and fail if any strike / automatic-loss field or value appears (KB
 * BR-024 / FR-034 — strikes remain concealed during live battle).
 *
 * <p>{@code BattleResultReadyEvent} is intentionally excluded: final strike totals are disclosed
 * only on the result page, not as live-phase traffic.
 */
@DisplayName("1316 no live strike disclosure")
final class NoLiveStrikeDisclosureTest {
    private static final OffsetDateTime T = OffsetDateTime.parse("2026-07-23T12:00:00Z");
    private static final UUID BATTLE = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID EVENT = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID CORR = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID ACCOUNT_A = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID ACCOUNT_B = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

    /**
     * JSON property names that must never appear on live wires / logs / analytics for an active
     * battle.
     */
    private static final List<String> FORBIDDEN_FIELD_TOKENS = List.of(
            "strikeTotal",
            "strikeTotals",
            "liveStrikeTotals",
            "strikes",
            "strikeCreated",
            "strikeAgainst",
            "concealedStrikes",
            "automaticLoss",
            "automatic_loss",
            "autoLoss",
            "auto_loss",
            "DOUBLE_DISQUALIFICATION",
            "accountAStrikes",
            "accountBStrikes",
            "penaltyPoints");

    private static final Pattern FORBIDDEN_VALUE_PATTERN = Pattern.compile(
            "(?i)(\\bstrike(s|Total|Totals)?\\b|\\bautomatic[-_ ]?loss\\b|\\bauto[-_ ]?loss\\b|"
                    + "\\bDOUBLE_DISQUALIFICATION\\b|\"strikeCreated\"\\s*:\\s*true)");

    private final JsonMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    @Test
    void serialisedLiveModelsNeverDiscloseStrikeOrAutomaticLoss() throws Exception {
        List<NamedPayload> payloads = new ArrayList<>();
        payloads.add(new NamedPayload("REST GetBattleSnapshotResponse", restSnapshot()));
        payloads.addAll(liveWebSocketEvents());
        payloads.addAll(projectionMappedLiveEvents());
        payloads.add(new NamedPayload("notification LiveBattleNotificationEvent", liveNotification()));
        payloads.add(new NamedPayload("log LiveBattleLogModel", liveLogModel()));
        payloads.add(new NamedPayload("analytics LiveBattleAnalyticsEvent", liveAnalytics()));
        payloads.add(new NamedPayload(
                "BattleProjectionService.publicFields",
                Map.of(
                        "battleId", BATTLE.toString(),
                        "state", "ACTIVE",
                        "round", 3,
                        "revealState", "OWN_SUBMITTED",
                        "ownSubmittedScore", 7)));

        for (String sensitive : BattleProjectionService.OMITTED_SENSITIVE_FIELDS) {
            if (sensitive.toLowerCase(Locale.ROOT).contains("strike")) {
                Map<String, Object> withLeak = new LinkedHashMap<>();
                withLeak.put("battleId", BATTLE.toString());
                withLeak.put(sensitive, 4);
                assertFalse(
                        isLiveSafe(mapper.writeValueAsString(withLeak)),
                        "detector must catch OMITTED field " + sensitive);
            }
        }

        for (NamedPayload named : payloads) {
            String json = mapper.writeValueAsString(named.payload());
            assertNoStrikeDisclosure(named.name(), json);
        }
    }

    @Test
    void detectorRejectsDeliberateLeakPayloads() throws Exception {
        Map<String, Object> leak = Map.of("strikeTotal", 3, "automaticLoss", true);
        String json = mapper.writeValueAsString(leak);
        assertFalse(isLiveSafe(json), "must fail when strikeTotal is present");
        assertFalse(
                isLiveSafe("{\"note\":\"player automatic loss applied\"}"),
                "must fail on automatic loss free text");
    }

    private static GetBattleSnapshotResponse restSnapshot() {
        return new GetBattleSnapshotResponse(
                BATTLE,
                GetBattleSnapshotResponse.State.ACTIVE,
                12L,
                T.plusMinutes(1),
                new GetBattleSnapshotResponse.ParticipantState(ACCOUNT_A, true, true, false),
                new GetBattleSnapshotResponse.SafeOpponent(
                        ACCOUNT_B, "BlueFalcon", "avatar-07", true, true));
    }

    private List<NamedPayload> liveWebSocketEvents() {
        List<NamedPayload> list = new ArrayList<>();
        list.add(new NamedPayload(
                "StateSnapshotEvent",
                new StateSnapshotEvent(
                        "1.0",
                        EVENT,
                        StateSnapshotEvent.Type.STATE_SNAPSHOT,
                        BATTLE,
                        15,
                        T,
                        CORR,
                        new StateSnapshotEvent.Payload(
                                new StateSnapshotEvent.Battle(
                                        BATTLE,
                                        new StateSnapshotEvent.Participant(ACCOUNT_A, true, true, true),
                                        new StateSnapshotEvent.Opponent(
                                                ACCOUNT_B, "BlueFalcon", "avatar-07", true, true)),
                                15,
                                StateSnapshotEvent.State.ACTIVE,
                                new StateSnapshotEvent.Round(2, StateSnapshotEvent.Phase.SCORING),
                                new StateSnapshotEvent.Deadlines(T.plusSeconds(30), null, null, null),
                                new StateSnapshotEvent.ParticipantScores(
                                        StateSnapshotEvent.RevealState.OWN_SUBMITTED, 8, null, null)))));
        list.add(new NamedPayload(
                "PeerScoreAcceptedEvent",
                new PeerScoreAcceptedEvent(
                        "1.0",
                        EVENT,
                        PeerScoreAcceptedEvent.Type.PEER_SCORE_ACCEPTED,
                        BATTLE,
                        16,
                        T,
                        CORR,
                        new PeerScoreAcceptedEvent.Payload(2, UUID.randomUUID(), T, 8))));
        list.add(new NamedPayload(
                "BothScoresLockedEvent",
                new BothScoresLockedEvent(
                        "1.0",
                        EVENT,
                        BothScoresLockedEvent.Type.BOTH_SCORES_LOCKED,
                        BATTLE,
                        17,
                        T,
                        CORR,
                        new BothScoresLockedEvent.Payload(2, T))));
        list.add(new NamedPayload(
                "ScoresRevealedEvent",
                new ScoresRevealedEvent(
                        "1.0",
                        EVENT,
                        ScoresRevealedEvent.Type.SCORES_REVEALED,
                        BATTLE,
                        18,
                        T,
                        CORR,
                        new ScoresRevealedEvent.Payload(
                                2,
                                UUID.randomUUID(),
                                7,
                                ScoresRevealedEvent.OpponentReceivedState.REVEALED))));
        list.add(new NamedPayload(
                "FairnessResponseAcceptedEvent",
                new FairnessResponseAcceptedEvent(
                        "1.0",
                        EVENT,
                        FairnessResponseAcceptedEvent.Type.FAIRNESS_RESPONSE_ACCEPTED,
                        BATTLE,
                        19,
                        T,
                        CORR,
                        new FairnessResponseAcceptedEvent.Payload(
                                2, FairnessResponseAcceptedEvent.Response.UNFAIR, T))));
        list.add(new NamedPayload(
                "RoundStartedEvent",
                new RoundStartedEvent(
                        "1.0",
                        EVENT,
                        RoundStartedEvent.Type.ROUND_STARTED,
                        BATTLE,
                        20,
                        T,
                        CORR,
                        new RoundStartedEvent.Payload(
                                1,
                                UUID.randomUUID(),
                                "What is curiosity?",
                                "Score honesty 0-10",
                                RoundStartedEvent.Seat.A,
                                T.plusSeconds(60)))));
        list.add(new NamedPayload(
                "RoundDiscussionStartedEvent",
                new RoundDiscussionStartedEvent(
                        "1.0",
                        EVENT,
                        RoundDiscussionStartedEvent.Type.ROUND_DISCUSSION_STARTED,
                        BATTLE,
                        21,
                        T,
                        CORR,
                        new RoundDiscussionStartedEvent.Payload(
                                2, T, T.plusSeconds(60), T.plusSeconds(120)))));
        list.add(new NamedPayload(
                "RoundCompletedEvent",
                new RoundCompletedEvent(
                        "1.0",
                        EVENT,
                        RoundCompletedEvent.Type.ROUND_COMPLETED,
                        BATTLE,
                        22,
                        T,
                        CORR,
                        new RoundCompletedEvent.Payload(2, T, 3))));
        list.add(new NamedPayload(
                "AnswerTurnStartedEvent",
                new AnswerTurnStartedEvent(
                        "1.0",
                        EVENT,
                        AnswerTurnStartedEvent.Type.ANSWER_TURN_STARTED,
                        BATTLE,
                        23,
                        T,
                        CORR,
                        new AnswerTurnStartedEvent.Payload(
                                2,
                                UUID.randomUUID(),
                                AnswerTurnStartedEvent.Seat.A,
                                T.plusSeconds(45),
                                T.plusSeconds(30)))));
        list.add(new NamedPayload(
                "AnswerCompletedEvent",
                new AnswerCompletedEvent(
                        "1.0",
                        EVENT,
                        AnswerCompletedEvent.Type.ANSWER_COMPLETED,
                        BATTLE,
                        24,
                        T,
                        CORR,
                        new AnswerCompletedEvent.Payload(
                                2, UUID.randomUUID(), AnswerCompletedEvent.Seat.A))));
        list.add(new NamedPayload(
                "MatchFoundEvent",
                new MatchFoundEvent(
                        "1.0",
                        EVENT,
                        MatchFoundEvent.Type.MATCH_FOUND,
                        BATTLE,
                        1,
                        T,
                        CORR,
                        new MatchFoundEvent.Payload(
                                UUID.randomUUID(),
                                new MatchFoundEvent.SafeOpponent(ACCOUNT_B, "BlueFalcon", "avatar-07"),
                                T.plusSeconds(30),
                                MatchFoundEvent.Mode.RANDOM,
                                null))));
        list.add(new NamedPayload(
                "MatchReleasedEvent",
                new MatchReleasedEvent(
                        "1.0",
                        EVENT,
                        MatchReleasedEvent.Type.MATCH_RELEASED,
                        BATTLE,
                        2,
                        T,
                        CORR,
                        new MatchReleasedEvent.Payload(
                                UUID.randomUUID(), MatchReleasedEvent.Reason.DECLINED, T.plusMinutes(5)))));
        list.add(new NamedPayload(
                "QueueJoinedEvent",
                new QueueJoinedEvent(
                        "1.0",
                        EVENT,
                        QueueJoinedEvent.Type.QUEUE_JOINED,
                        BATTLE,
                        0,
                        T,
                        CORR,
                        new QueueJoinedEvent.Payload(
                                UUID.randomUUID(),
                                QueueJoinedEvent.Mode.RANDOM,
                                "en-random",
                                T,
                                QueueJoinedEvent.Status.WAITING))));
        list.add(new NamedPayload(
                "MediaGrantReadyEvent",
                new MediaGrantReadyEvent(
                        "1.0",
                        EVENT,
                        MediaGrantReadyEvent.Type.MEDIA_GRANT_READY,
                        BATTLE,
                        3,
                        T,
                        CORR,
                        new MediaGrantReadyEvent.Payload(BATTLE, true, T.plusMinutes(5)))));
        list.add(new NamedPayload(
                "CompetitionOptionsEvent",
                new CompetitionOptionsEvent(
                        "1.0",
                        EVENT,
                        CompetitionOptionsEvent.Type.COMPETITION_OPTIONS,
                        BATTLE,
                        4,
                        T,
                        CORR,
                        new CompetitionOptionsEvent.Payload(
                                1L,
                                List.of(new CompetitionOptionsEvent.Option(
                                        UUID.randomUUID(),
                                        "General curiosity",
                                        List.of(),
                                        CompetitionOptionsEvent.Difficulty.BEGINNER,
                                        CompetitionOptionsEvent.ActivityBucket.MODERATE))))));
        list.add(new NamedPayload(
                "CompetitionSelectedEvent",
                new CompetitionSelectedEvent(
                        "1.0",
                        EVENT,
                        CompetitionSelectedEvent.Type.COMPETITION_SELECTED,
                        BATTLE,
                        5,
                        T,
                        CORR,
                        new CompetitionSelectedEvent.Payload(
                                UUID.randomUUID(),
                                "General curiosity",
                                CompetitionSelectedEvent.SelectionReason.COMMON))));
        list.add(new NamedPayload(
                "ExperienceUpdatedEvent",
                new ExperienceUpdatedEvent(
                        "1.0",
                        EVENT,
                        ExperienceUpdatedEvent.Type.EXPERIENCE_UPDATED,
                        BATTLE,
                        6,
                        T,
                        CORR,
                        new ExperienceUpdatedEvent.Payload(120, 15, 135, "curious.rookie", "1.0"))));
        list.add(new NamedPayload(
                "BattleTerminatedEvent",
                new BattleTerminatedEvent(
                        "1.0",
                        EVENT,
                        BattleTerminatedEvent.Type.BATTLE_TERMINATED,
                        BATTLE,
                        7,
                        T,
                        CORR,
                        new BattleTerminatedEvent.Payload(
                                BattleTerminatedEvent.Reason.USER_EXIT,
                                T,
                                BattleTerminatedEvent.ResultStatus.NOT_AVAILABLE,
                                true,
                                false))));
        return list;
    }

    private List<NamedPayload> projectionMappedLiveEvents() {
        List<NamedPayload> list = new ArrayList<>();
        var snapshotMapper = new ParticipantStateSnapshotProjectionMapper();
        var view = new ParticipantStateSnapshotProjectionMapper.ParticipantView(
                new StateSnapshotEvent.Participant(ACCOUNT_A, true, true, true),
                new StateSnapshotEvent.Opponent(ACCOUNT_B, "BlueFalcon", "avatar-07", true, true),
                new StateSnapshotEvent.ParticipantScores(
                        StateSnapshotEvent.RevealState.OWN_SUBMITTED, 8, null, null));
        // Internal source intentionally holds strikeTotal — wire projection must drop it
        var internal = new ParticipantStateSnapshotProjectionMapper.InternalSnapshot(
                "1.0",
                EVENT,
                BATTLE,
                15,
                T,
                CORR,
                List.of(ACCOUNT_A, ACCOUNT_B),
                StateSnapshotEvent.State.ACTIVE,
                new StateSnapshotEvent.Round(2, StateSnapshotEvent.Phase.SCORING),
                new StateSnapshotEvent.Deadlines(T.plusSeconds(30), null, null, null),
                Map.of(ACCOUNT_A, view),
                List.of(0.2),
                6,
                Map.of("email", "private@example.invalid"),
                "private report note",
                7);
        list.add(new NamedPayload(
                "mapped StateSnapshotEvent",
                snapshotMapper.map(internal, new ParticipantStateSnapshotProjectionMapper.Recipient(ACCOUNT_A))));

        var fairnessMapper = new ParticipantFairnessResponseAcceptedProjectionMapper();
        var internalFairness =
                new ParticipantFairnessResponseAcceptedProjectionMapper.InternalFairnessResponseAccepted(
                        "1.0",
                        EVENT,
                        BATTLE,
                        19,
                        T,
                        CORR,
                        ACCOUNT_A,
                        2,
                        FairnessResponseAcceptedEvent.Response.UNFAIR,
                        T,
                        true,
                        4,
                        List.of(0.1),
                        Map.of("email", "x@example.invalid"),
                        "notes");
        list.add(new NamedPayload(
                "mapped FairnessResponseAcceptedEvent",
                fairnessMapper.map(
                        internalFairness,
                        new ParticipantFairnessResponseAcceptedProjectionMapper.Recipient(ACCOUNT_A))));
        return list;
    }

    /**
     * Live push / in-app notification payload shape for an active battle (battle module boundary —
     * notification module has no battle-live event types yet).
     */
    private static Map<String, Object> liveNotification() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "BATTLE_ROUND_PROMPT");
        body.put("battleId", BATTLE.toString());
        body.put("roundNumber", 3);
        body.put("title", "Your turn to answer");
        body.put("body", "Round 3 is ready");
        return body;
    }

    /** Structured application log model for live battle transitions (no strike fields). */
    private static Map<String, Object> liveLogModel() {
        Map<String, Object> log = new LinkedHashMap<>();
        log.put("level", "INFO");
        log.put("event", "battle.state.transition");
        log.put("battleId", BATTLE.toString());
        log.put("fromState", "ACTIVE");
        log.put("toState", "ACTIVE");
        log.put("roundNumber", 3);
        log.put("sequence", 42);
        log.put("message", "peer score accepted");
        return log;
    }

    /** Redacted analytics envelope for live battle telemetry. */
    private static Map<String, Object> liveAnalytics() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("battlePhase", "SCORING");
        payload.put("roundNumber", 3);
        payload.put("language", "en");
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("name", "battle.round.scoring");
        event.put("schemaVersion", 1);
        event.put("consentClass", "OPTIONAL");
        event.put("payload", payload);
        return event;
    }

    private static void assertNoStrikeDisclosure(String name, String json) {
        if (!isLiveSafe(json)) {
            fail("Live disclosure leak in " + name + ": " + truncate(json));
        }
        String lower = json.toLowerCase(Locale.ROOT);
        for (String token : FORBIDDEN_FIELD_TOKENS) {
            String quoted = "\"" + token.toLowerCase(Locale.ROOT) + "\"";
            assertFalse(
                    lower.contains(quoted),
                    () -> "Forbidden field token '" + token + "' in " + name + ": " + truncate(json));
        }
    }

    private static boolean isLiveSafe(String json) {
        if (json == null) {
            return true;
        }
        String lower = json.toLowerCase(Locale.ROOT);
        for (String token : FORBIDDEN_FIELD_TOKENS) {
            if (lower.contains("\"" + token.toLowerCase(Locale.ROOT) + "\"")) {
                return false;
            }
        }
        return !FORBIDDEN_VALUE_PATTERN.matcher(json).find();
    }

    private static String truncate(String json) {
        return json.length() <= 400 ? json : json.substring(0, 400) + "...";
    }

    private record NamedPayload(String name, Object payload) {}
}
