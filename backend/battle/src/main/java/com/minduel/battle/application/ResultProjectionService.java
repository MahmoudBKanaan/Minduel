package com.minduel.battle.application;

import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.ProgressionAwardPort.ProgressionSnapshot;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleParticipant;
import com.minduel.battle.domain.BattleResult;
import com.minduel.battle.domain.BattleResultRepository;
import com.minduel.battle.domain.ParticipantSeat;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Final result projection (KB FR-033 / FR-034 / BR-024).
 *
 * <p>Returns aliases, avatars, raw scores, <b>final</b> strike totals, penalties, adjusted scores,
 * outcome and own progression. Omits per-round unfair markers and any live-phase strike leakage
 * beyond the authorised result surface.
 */
@Service
public class ResultProjectionService {
    public static final Set<String> OMITTED_FIELDS = Set.of(
            "perRoundUnfairMarkers",
            "unfairMarkers",
            "roundUnfairFlags",
            "liveStrikeTotals",
            "concealedStrikes",
            "email",
            "phone",
            "rawVector",
            "affinityVector");

    private final BattleResultRepository results;
    private final BattleAggregatePort aggregates;

    public ResultProjectionService(BattleResultRepository results, BattleAggregatePort aggregates) {
        this.results = Objects.requireNonNull(results, "results");
        this.aggregates = Objects.requireNonNull(aggregates, "aggregates");
    }

    public record ParticipantResultView(
            UUID accountId,
            ParticipantSeat seat,
            String alias,
            UUID avatarId,
            int rawScore,
            int strikeTotal,
            int penalty,
            int adjustedScore,
            boolean automaticLoss,
            boolean winner) {}

    public record OwnProgressionView(
            UUID accountId,
            BigDecimal previousTotal,
            BigDecimal amountAwarded,
            BigDecimal newTotal,
            String titleBand,
            boolean awarded) {}

    public record ResultProjection(
            UUID battleId,
            String outcome,
            ParticipantResultView seatA,
            ParticipantResultView seatB,
            OwnProgressionView ownProgression,
            Map<String, Object> publicFields) {
        public ResultProjection {
            publicFields = Map.copyOf(Objects.requireNonNull(publicFields, "publicFields"));
            for (String omitted : OMITTED_FIELDS) {
                if (publicFields.containsKey(omitted)) {
                    throw new IllegalArgumentException("result projection must omit " + omitted);
                }
            }
        }
    }

    public ResultProjection projectForAccount(
            UUID battleId, UUID viewerAccountId, ProgressionSnapshot ownProgression) {
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(viewerAccountId, "viewerAccountId");

        BattleResult result =
                results.findByBattleId(battleId).orElseThrow(ObjectForbiddenException::new);
        BattleAggregate aggregate =
                aggregates.findById(battleId).orElseThrow(ObjectForbiddenException::new);

        BattleParticipant self = aggregate.participants().stream()
                .filter(p -> p.accountId().equals(viewerAccountId))
                .findFirst()
                .orElseThrow(ObjectForbiddenException::new);

        BattleParticipant a = seat(aggregate, ParticipantSeat.A);
        BattleParticipant b = seat(aggregate, ParticipantSeat.B);

        ParticipantResultView viewA = view(
                a,
                ParticipantSeat.A,
                result.accountARawScore(),
                result.accountAStrikeTotal(),
                result.accountAPenaltyPoints(),
                result.accountAAdjustedScore(),
                result.accountAAutomaticLoss(),
                result.winnerAccountId());
        ParticipantResultView viewB = view(
                b,
                ParticipantSeat.B,
                result.accountBRawScore(),
                result.accountBStrikeTotal(),
                result.accountBPenaltyPoints(),
                result.accountBAdjustedScore(),
                result.accountBAutomaticLoss(),
                result.winnerAccountId());

        OwnProgressionView progression = null;
        if (ownProgression != null && ownProgression.accountId().equals(viewerAccountId)) {
            progression = new OwnProgressionView(
                    ownProgression.accountId(),
                    ownProgression.previousTotal(),
                    ownProgression.amountAwarded(),
                    ownProgression.newTotal(),
                    ownProgression.titleBand(),
                    ownProgression.awarded());
        }

        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("battleId", battleId.toString());
        fields.put("outcome", result.outcome());
        fields.put("viewerSeat", self.seat());
        fields.put("aliasA", a.publicAliasSnapshot());
        fields.put("aliasB", b.publicAliasSnapshot());
        fields.put("avatarA", a.avatarSnapshot().toString());
        fields.put("avatarB", b.avatarSnapshot().toString());
        fields.put("rawScoreA", result.accountARawScore());
        fields.put("rawScoreB", result.accountBRawScore());
        fields.put("strikeTotalA", result.accountAStrikeTotal());
        fields.put("strikeTotalB", result.accountBStrikeTotal());
        fields.put("penaltyA", result.accountAPenaltyPoints());
        fields.put("penaltyB", result.accountBPenaltyPoints());
        fields.put("adjustedScoreA", result.accountAAdjustedScore());
        fields.put("adjustedScoreB", result.accountBAdjustedScore());
        // Explicitly omit per-round unfair markers and live-only strike bags.

        return new ResultProjection(
                battleId, result.outcome(), viewA, viewB, progression, fields);
    }

    private static ParticipantResultView view(
            BattleParticipant p,
            ParticipantSeat seat,
            int raw,
            int strikes,
            int penalty,
            int adjusted,
            boolean autoLoss,
            UUID winnerAccountId) {
        boolean winner = winnerAccountId != null && winnerAccountId.equals(p.accountId());
        return new ParticipantResultView(
                p.accountId(),
                seat,
                p.publicAliasSnapshot(),
                p.avatarSnapshot(),
                raw,
                strikes,
                penalty,
                adjusted,
                autoLoss,
                winner);
    }

    private static BattleParticipant seat(BattleAggregate aggregate, ParticipantSeat seat) {
        return aggregate.participants().stream()
                .filter(p -> seat.name().equals(p.seat()))
                .findFirst()
                .orElseThrow(StateConflictException::new);
    }
}
