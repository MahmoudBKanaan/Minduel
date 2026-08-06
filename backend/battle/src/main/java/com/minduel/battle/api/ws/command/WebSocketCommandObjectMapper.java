package com.minduel.battle.api.ws.command;

import java.nio.charset.StandardCharsets;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.type.LogicalType;

public final class WebSocketCommandObjectMapper {
    public static final int MAX_TEXT_FRAME_BYTES = 16 * 1024;
    private final JsonMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .withCoercionConfig(
                    LogicalType.Integer, config -> config.setCoercion(CoercionInputShape.Float, CoercionAction.Fail))
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .build();

    public MatchAcceptCommand readMatchAcceptTextFrame(String frame) throws JacksonException {
        if (frame == null || frame.getBytes(StandardCharsets.UTF_8).length > MAX_TEXT_FRAME_BYTES) {
            throw new IllegalArgumentException("Text frame exceeds 16 KiB");
        }
        return mapper.readValue(frame, MatchAcceptCommand.class);
    }

    public MatchAcceptCommand readMatchAcceptBinaryFrame(byte[] frame) {
        throw new IllegalArgumentException("Binary WebSocket commands are prohibited");
    }

    public CompetitionVoteCommand readCompetitionVoteTextFrame(String frame) throws JacksonException {
        if (frame == null || frame.getBytes(StandardCharsets.UTF_8).length > MAX_TEXT_FRAME_BYTES) {
            throw new IllegalArgumentException("Text frame exceeds 16 KiB");
        }
        return mapper.readValue(frame, CompetitionVoteCommand.class);
    }

    public AnswerStartedCommand readAnswerStartedTextFrame(String frame) throws JacksonException {
        if (frame == null || frame.getBytes(StandardCharsets.UTF_8).length > MAX_TEXT_FRAME_BYTES) {
            throw new IllegalArgumentException("Text frame exceeds 16 KiB");
        }
        return mapper.readValue(frame, AnswerStartedCommand.class);
    }

    public AnswerCompletedCommand readAnswerCompletedTextFrame(String frame) throws JacksonException {
        if (frame == null || frame.getBytes(StandardCharsets.UTF_8).length > MAX_TEXT_FRAME_BYTES) {
            throw new IllegalArgumentException("Text frame exceeds 16 KiB");
        }
        return mapper.readValue(frame, AnswerCompletedCommand.class);
    }

    public AnswerCompletedCommand readAnswerCompletedBinaryFrame(byte[] frame) {
        throw new IllegalArgumentException("Binary WebSocket commands are prohibited");
    }

    public SubmitPeerScoreCommand readSubmitPeerScoreTextFrame(String frame) throws JacksonException {
        if (frame == null || frame.getBytes(StandardCharsets.UTF_8).length > MAX_TEXT_FRAME_BYTES) {
            throw new IllegalArgumentException("Text frame exceeds 16 KiB");
        }
        return mapper.readValue(frame, SubmitPeerScoreCommand.class);
    }

    public SubmitPeerScoreCommand readSubmitPeerScoreBinaryFrame(byte[] frame) {
        throw new IllegalArgumentException("Binary WebSocket commands are prohibited");
    }

    public SubmitFairnessResponseCommand readSubmitFairnessResponseTextFrame(String frame) throws JacksonException {
        if (frame == null || frame.getBytes(StandardCharsets.UTF_8).length > MAX_TEXT_FRAME_BYTES) {
            throw new IllegalArgumentException("Text frame exceeds 16 KiB");
        }
        return mapper.readValue(frame, SubmitFairnessResponseCommand.class);
    }

    public SubmitFairnessResponseCommand readSubmitFairnessResponseBinaryFrame(byte[] frame) {
        throw new IllegalArgumentException("Binary WebSocket commands are prohibited");
    }

    public DiscussionReadyCommand readDiscussionReadyTextFrame(String frame) throws JacksonException {
        if (frame == null || frame.getBytes(StandardCharsets.UTF_8).length > MAX_TEXT_FRAME_BYTES) {
            throw new IllegalArgumentException("Text frame exceeds 16 KiB");
        }
        return mapper.readValue(frame, DiscussionReadyCommand.class);
    }

    public DiscussionReadyCommand readDiscussionReadyBinaryFrame(byte[] frame) {
        throw new IllegalArgumentException("Binary WebSocket commands are prohibited");
    }

    public NextRoundReadyCommand readNextRoundReadyTextFrame(String frame) throws JacksonException {
        if (frame == null || frame.getBytes(StandardCharsets.UTF_8).length > MAX_TEXT_FRAME_BYTES) {
            throw new IllegalArgumentException("Text frame exceeds 16 KiB");
        }
        return mapper.readValue(frame, NextRoundReadyCommand.class);
    }

    public NextRoundReadyCommand readNextRoundReadyBinaryFrame(byte[] frame) {
        throw new IllegalArgumentException("Binary WebSocket commands are prohibited");
    }

    public LeaveBattleCommand readLeaveBattleTextFrame(String frame) throws JacksonException {
        if (frame == null || frame.getBytes(StandardCharsets.UTF_8).length > MAX_TEXT_FRAME_BYTES) {
            throw new IllegalArgumentException("Text frame exceeds 16 KiB");
        }
        return mapper.readValue(frame, LeaveBattleCommand.class);
    }

    public LeaveBattleCommand readLeaveBattleBinaryFrame(byte[] frame) {
        throw new IllegalArgumentException("Binary WebSocket commands are prohibited");
    }

    public HeartbeatCommand readHeartbeatTextFrame(String frame) throws JacksonException {
        if (frame == null || frame.getBytes(StandardCharsets.UTF_8).length > MAX_TEXT_FRAME_BYTES) {
            throw new IllegalArgumentException("Text frame exceeds 16 KiB");
        }
        return mapper.readValue(frame, HeartbeatCommand.class);
    }

    public HeartbeatCommand readHeartbeatBinaryFrame(byte[] frame) {
        throw new IllegalArgumentException("Binary WebSocket commands are prohibited");
    }

    public AckCommand readAckTextFrame(String frame) throws JacksonException {
        if (frame == null || frame.getBytes(StandardCharsets.UTF_8).length > MAX_TEXT_FRAME_BYTES) {
            throw new IllegalArgumentException("Text frame exceeds 16 KiB");
        }
        return mapper.readValue(frame, AckCommand.class);
    }

    public AckCommand readAckBinaryFrame(byte[] frame) {
        throw new IllegalArgumentException("Binary WebSocket commands are prohibited");
    }
}
