package com.minduel.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.battle.api.ws.WebSocketGateway;
import com.minduel.battle.api.ws.command.AckCommand;
import com.minduel.battle.api.ws.command.AnswerCompletedCommand;
import com.minduel.battle.api.ws.command.AnswerStartedCommand;
import com.minduel.battle.api.ws.command.CompetitionVoteCommand;
import com.minduel.battle.api.ws.command.DiscussionReadyCommand;
import com.minduel.battle.api.ws.command.HeartbeatCommand;
import com.minduel.battle.api.ws.command.LeaveBattleCommand;
import com.minduel.battle.api.ws.command.MatchAcceptCommand;
import com.minduel.battle.api.ws.command.NextRoundReadyCommand;
import com.minduel.battle.api.ws.command.SubmitFairnessResponseCommand;
import com.minduel.battle.api.ws.command.SubmitPeerScoreCommand;
import com.minduel.battle.api.ws.command.WebSocketCommandObjectMapper;
import com.minduel.battle.application.BattleCommandService;
import com.minduel.battle.application.HandleDiscussionReadyUseCase;
import com.minduel.battle.application.HandleNextRoundReadyUseCase;
import com.minduel.battle.application.LeaveBattleUseCase;
import com.minduel.battle.domain.BattleCommand;
import com.minduel.battle.infrastructure.ws.ReplayBufferRepository;
import com.minduel.common.redis.RedisKeys;
import com.minduel.identity.domain.AccountRepository;
import com.minduel.identity.domain.AccountStatus;
import com.minduel.identity.domain.SessionRepository;
import com.minduel.identity.infrastructure.token.AccessTokenService;
import com.minduel.matchmaking.application.AcceptMatchCommand;
import com.minduel.matchmaking.application.RespondToMatchUseCase;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;

/** Binds the strict battle protocol gateway to authenticated local runtime use cases and events. */
@Configuration(proxyBeanMethods = false)
class BattleWebSocketRuntimeConfig {
    private static final DefaultRedisScript<Long> ADVANCE_ACK = new DefaultRedisScript<>(
            "local current=redis.call('GET',KEYS[1]); "
                    + "if current and tonumber(ARGV[1])<=tonumber(current) then return 0 end; "
                    + "redis.call('SET',KEYS[1],ARGV[1],'PX',ARGV[2]); return 1",
            Long.class);

    @Bean
    WebSocketCommandObjectMapper webSocketCommandObjectMapper() {
        return new WebSocketCommandObjectMapper();
    }

    @Bean
    WebSocketGateway webSocketGateway(
            AccessTokenService tokens,
            AccountRepository accounts,
            SessionRepository sessions,
            StringRedisTemplate redis,
            WebSocketGateway.StrictCommandDispatcher commands,
            WebSocketCommandObjectMapper mapper,
            Clock clock) {
        WebSocketGateway.BearerTokenAuthenticator authentication = token -> {
            AccessTokenService.AccessTokenClaims claims;
            try {
                claims = tokens.verify(token);
            } catch (RuntimeException invalid) {
                throw new WebSocketGateway.UpgradeRejected(401, "Invalid access token");
            }
            var account = accounts.findById(claims.accountId())
                    .filter(value -> value.status() == AccountStatus.ACTIVE)
                    .orElseThrow(() -> new WebSocketGateway.UpgradeRejected(403, "Account is not active"));
            sessions.findById(claims.sessionId())
                    .filter(value -> value.isBoundToAccount(account.id()) && value.isActive(clock.instant()))
                    .orElseThrow(() -> new WebSocketGateway.UpgradeRejected(401, "Session is not active"));
            return new WebSocketGateway.AuthenticatedParticipant(account.id(), account.id(), claims.sessionId());
        };
        WebSocketGateway.SchemaVersionNegotiator versions =
                offered -> offered.contains("1.0") ? "1.0" : throwUpgradeRequired();
        WebSocketGateway.ParticipantSessionRegistry registry = new RedisParticipantSessionRegistry(redis);
        return new WebSocketGateway(authentication, versions, registry, commands, mapper);
    }

    @Bean
    WebSocketGateway.StrictCommandDispatcher webSocketCommandDispatcher(
            BattleCommandService battles,
            RespondToMatchUseCase matches,
            HandleDiscussionReadyUseCase discussion,
            HandleNextRoundReadyUseCase readiness,
            LeaveBattleUseCase leave,
            JdbcTemplate jdbc,
            StringRedisTemplate redis,
            Clock clock) {
        return (command, session) ->
                dispatch(command, session, battles, matches, discussion, readiness, leave, jdbc, redis, clock);
    }

    @Bean
    ReplayBufferRepository participantReplayBuffer(StringRedisTemplate redis) {
        return new ReplayBufferRepository(redis);
    }

    @Bean
    WebSocketMaintenance webSocketMaintenance(WebSocketGateway gateway) {
        return new WebSocketMaintenance(gateway);
    }

    @Bean
    BattleParticipantEventProjector battleParticipantEventProjector(
            JdbcTemplate jdbc,
            StringRedisTemplate redis,
            ReplayBufferRepository replay,
            ObjectMapper mapper,
            Clock clock) {
        return new BattleParticipantEventProjector(jdbc, redis, replay, mapper, clock);
    }

    private static WebSocketGateway.DispatchResult dispatch(
            Object command,
            WebSocketGateway.ParticipantSession session,
            BattleCommandService battles,
            RespondToMatchUseCase matches,
            HandleDiscussionReadyUseCase discussion,
            HandleNextRoundReadyUseCase readiness,
            LeaveBattleUseCase leave,
            JdbcTemplate jdbc,
            StringRedisTemplate redis,
            Clock clock) {
        UUID accountId = session.accountId();
        UUID correlationId = UUID.randomUUID();
        var battleActor =
                new com.minduel.battle.application.ActorContext(correlationId, Optional.of(accountId), "websocket");
        if (command instanceof MatchAcceptCommand value) {
            matches.respond(
                    new AcceptMatchCommand(
                            value.payload().matchId(),
                            AcceptMatchCommand.Decision.valueOf(
                                    value.payload().decision().name()),
                            value.payload().expectedLeaseVersion(),
                            value.clientCommandId().toString()),
                    new com.minduel.matchmaking.application.ActorContext(
                            correlationId, Optional.of(accountId), "websocket"));
            return WebSocketGateway.DispatchResult.APPLIED;
        }
        if (command instanceof DiscussionReadyCommand value) {
            discussion.handle(
                    new HandleDiscussionReadyUseCase.DiscussionReadyCommand(
                            value.battleId(),
                            value.payload().roundNumber(),
                            value.payload().ready(),
                            value.payload().requestExtension(),
                            value.clientCommandId(),
                            value.expectedSequence()),
                    battleActor);
            return WebSocketGateway.DispatchResult.APPLIED;
        }
        if (command instanceof NextRoundReadyCommand value) {
            readiness.handle(
                    new HandleNextRoundReadyUseCase.NextRoundReadyCommand(
                            value.battleId(),
                            value.payload().roundNumber(),
                            value.payload().ready(),
                            value.clientCommandId(),
                            value.expectedSequence()),
                    battleActor);
            return WebSocketGateway.DispatchResult.APPLIED;
        }
        if (command instanceof LeaveBattleCommand value) {
            leave.leave(
                    new LeaveBattleUseCase.LeaveCommand(
                            value.battleId(),
                            switch (value.payload().reason()) {
                                case USER_EXIT -> BattleCommand.LeaveReason.USER_LEFT;
                                case SAFETY -> BattleCommand.LeaveReason.SAFETY;
                                case TECHNICAL -> BattleCommand.LeaveReason.MEDIA_FAILURE;
                            },
                            value.payload().reportIntent(),
                            null,
                            null,
                            value.clientCommandId(),
                            value.expectedSequence()),
                    battleActor);
            return WebSocketGateway.DispatchResult.APPLIED;
        }
        if (command instanceof AckCommand value) {
            Long advanced = redis.execute(
                    ADVANCE_ACK,
                    List.of("battle-ack:" + value.battleId() + ':' + accountId),
                    Long.toString(value.payload().acknowledgedSequence()),
                    Long.toString(Duration.ofHours(24).toMillis()));
            return Long.valueOf(1).equals(advanced)
                    ? WebSocketGateway.DispatchResult.ACKNOWLEDGED
                    : WebSocketGateway.DispatchResult.DUPLICATE;
        }
        BattleCommand domain = toDomainCommand(command, accountId, jdbc, clock);
        BattleCommandService.CommandResult outcome = battles.execute(domain);
        return switch (outcome.outcome()) {
            case APPLIED -> WebSocketGateway.DispatchResult.APPLIED;
            case DUPLICATE -> WebSocketGateway.DispatchResult.DUPLICATE;
            case CONFLICT -> WebSocketGateway.DispatchResult.STALE_SEQUENCE;
            case NOT_FOUND, REJECTED -> throw new WebSocketGateway.ProtocolViolation(outcome.detail());
        };
    }

    private static BattleCommand toDomainCommand(Object command, UUID accountId, JdbcTemplate jdbc, Clock clock) {
        var now = clock.instant();
        if (command instanceof CompetitionVoteCommand value)
            return new BattleCommand.CastCompetitionVote(
                    accountId,
                    value.battleId(),
                    value.clientCommandId(),
                    value.expectedSequence(),
                    now,
                    value.payload().competitionVersionId());
        if (command instanceof AnswerStartedCommand value)
            return new BattleCommand.AnswerStarted(
                    accountId,
                    value.battleId(),
                    value.clientCommandId(),
                    value.expectedSequence(),
                    now,
                    value.payload().roundNumber(),
                    value.payload().answerTurnId());
        if (command instanceof AnswerCompletedCommand value)
            return new BattleCommand.AnswerCompleted(
                    accountId,
                    value.battleId(),
                    value.clientCommandId(),
                    value.expectedSequence(),
                    now,
                    value.payload().roundNumber(),
                    value.payload().answerTurnId());
        if (command instanceof SubmitPeerScoreCommand value)
            return new BattleCommand.SubmitPeerScore(
                    accountId,
                    value.battleId(),
                    value.clientCommandId(),
                    value.expectedSequence(),
                    now,
                    value.payload().roundNumber(),
                    opponent(jdbc, value.battleId(), accountId),
                    value.payload().score());
        if (command instanceof SubmitFairnessResponseCommand value)
            return new BattleCommand.SubmitFairnessResponse(
                    accountId,
                    value.battleId(),
                    value.clientCommandId(),
                    value.expectedSequence(),
                    now,
                    value.payload().roundNumber(),
                    BattleCommand.FairnessVerdict.valueOf(
                            value.payload().response().name()));
        if (command instanceof HeartbeatCommand value)
            return new BattleCommand.Heartbeat(
                    accountId,
                    value.battleId(),
                    value.clientCommandId(),
                    value.expectedSequence(),
                    now,
                    Math.toIntExact(value.payload().lastReceivedSequence()));
        throw new WebSocketGateway.ProtocolViolation("Unsupported command mapping");
    }

    private static UUID opponent(JdbcTemplate jdbc, UUID battleId, UUID accountId) {
        List<UUID> opponents = jdbc.queryForList(
                "SELECT account_id FROM minduel.battle_participant WHERE battle_id=? AND account_id<>?",
                UUID.class,
                battleId,
                accountId);
        if (opponents.size() != 1) throw new WebSocketGateway.ProtocolViolation("Battle opponent unavailable");
        return opponents.getFirst();
    }

    private static String throwUpgradeRequired() {
        throw new WebSocketGateway.UpgradeRejected(426, "Schema 1.0 subprotocol required");
    }

    private static final class RedisParticipantSessionRegistry implements WebSocketGateway.ParticipantSessionRegistry {
        private static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>(
                "if redis.call('GET',KEYS[1])==ARGV[1] then redis.call('DEL',KEYS[1]); "
                        + "redis.call('DEL',KEYS[2]); return 1 end; return 0",
                Long.class);
        private static final DefaultRedisScript<Long> RENEW = new DefaultRedisScript<>(
                "if redis.call('GET',KEYS[1])==ARGV[1] then redis.call('PEXPIRE',KEYS[1],ARGV[2]); "
                        + "redis.call('SET',KEYS[2],ARGV[3],'PX',ARGV[4]); return 1 end; return 0",
                Long.class);
        private final StringRedisTemplate redis;

        private RedisParticipantSessionRegistry(StringRedisTemplate redis) {
            this.redis = redis;
        }

        @Override
        public WebSocketGateway.ParticipantSession bindExactlyOne(
                UUID connectionId, UUID accountId, UUID participantId, UUID sessionId) {
            String key = "minduel:ws:session:" + sessionId;
            if (!Boolean.TRUE.equals(
                    redis.opsForValue().setIfAbsent(key, connectionId.toString(), Duration.ofMinutes(2)))) {
                throw new WebSocketGateway.UpgradeRejected(409, "Session already has a WebSocket");
            }
            redis.opsForValue().set(RedisKeys.presence(accountId), sessionId.toString(), RedisKeys.presenceTtl());
            return new WebSocketGateway.ParticipantSession(connectionId, accountId, participantId, sessionId);
        }

        @Override
        public void unbind(WebSocketGateway.ParticipantSession session) {
            redis.execute(
                    RELEASE,
                    List.of("minduel:ws:session:" + session.sessionId(), RedisKeys.presence(session.accountId())),
                    session.connectionId().toString());
        }

        @Override
        public void touch(WebSocketGateway.ParticipantSession session) {
            redis.execute(
                    RENEW,
                    List.of("minduel:ws:session:" + session.sessionId(), RedisKeys.presence(session.accountId())),
                    session.connectionId().toString(),
                    Long.toString(Duration.ofMinutes(2).toMillis()),
                    session.sessionId().toString(),
                    Long.toString(RedisKeys.presenceTtl().toMillis()));
        }
    }

    static final class WebSocketMaintenance {
        private final WebSocketGateway gateway;

        WebSocketMaintenance(WebSocketGateway gateway) {
            this.gateway = gateway;
        }

        @Scheduled(fixedDelay = 15_000)
        void closeIdleConnections() {
            gateway.closeIdleConnections();
        }
    }

    static final class BattleParticipantEventProjector {
        private final JdbcTemplate jdbc;
        private final StringRedisTemplate redis;
        private final ReplayBufferRepository replay;
        private final ObjectMapper mapper;
        private final Clock clock;

        BattleParticipantEventProjector(
                JdbcTemplate jdbc,
                StringRedisTemplate redis,
                ReplayBufferRepository replay,
                ObjectMapper mapper,
                Clock clock) {
            this.jdbc = jdbc;
            this.redis = redis;
            this.replay = replay;
            this.mapper = mapper;
            this.clock = clock;
        }

        @EventListener
        void onOutboxEvent(OutboxRuntimeConfig.LocalOutboxDomainEvent event) {
            if (!"battle".equals(event.aggregateType())) return;
            Object rawSequence = event.safePayload().get("sequence");
            if (!(rawSequence instanceof Number number)) return;
            long sequence = number.longValue();
            List<Map<String, Object>> recipients = jdbc.queryForList(
                    "SELECT account_id FROM minduel.battle_participant WHERE battle_id=?", event.aggregateId());
            for (Map<String, Object> recipient : recipients) {
                UUID accountId = (UUID) recipient.get("account_id");
                UUID participantId = accountId;
                try {
                    String json = mapper.writeValueAsString(Map.of(
                            "schemaVersion", "1.0",
                            "eventId", event.id().toString(),
                            "type", event.eventType(),
                            "battleId", event.aggregateId().toString(),
                            "sequence", sequence,
                            "serverTime", clock.instant().toString(),
                            "correlationId", event.id().toString(),
                            "payload", event.safePayload()));
                    replay.append(event.aggregateId(), participantId, sequence, "1.0", json);
                    redis.convertAndSend("participant-events:" + accountId, json);
                } catch (Exception failure) {
                    throw new IllegalStateException("Recipient WebSocket projection failed", failure);
                }
            }
        }
    }
}
