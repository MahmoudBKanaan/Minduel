package com.minduel.battle.api;

import com.minduel.battle.api.model.GetBattleSnapshotRequest;
import com.minduel.battle.api.model.GetBattleSnapshotResponse;
import com.minduel.battle.application.ActorContext;
import com.minduel.battle.application.ActorContextResolver;
import com.minduel.battle.application.BattleSnapshotResult;
import com.minduel.battle.application.GetBattleSnapshotQuery;
import com.minduel.battle.application.GetBattleSnapshotUseCase;
import jakarta.validation.constraints.Min;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/battles")
@Validated
public final class BattleSnapshotController {
    private final GetBattleSnapshotUseCase useCase;
    private final ActorContextResolver actors;

    public BattleSnapshotController(GetBattleSnapshotUseCase useCase, ActorContextResolver actors) {
        this.useCase = useCase;
        this.actors = actors;
    }

    @GetMapping("/{battleId}/snapshot")
    public ResponseEntity<GetBattleSnapshotResponse> getSnapshot(
            @PathVariable("battleId") UUID battleId,
            @RequestParam(name = "afterSequence", required = false) @Min(0) Long afterSequence,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        GetBattleSnapshotRequest request = new GetBattleSnapshotRequest(battleId, afterSequence);
        ActorContext actor = actors.resolve(Optional.ofNullable(correlationId));
        BattleSnapshotResult result =
                useCase.get(new GetBattleSnapshotQuery(request.battleId(), request.afterSequence()), actor);
        GetBattleSnapshotResponse.ParticipantState participant = new GetBattleSnapshotResponse.ParticipantState(
                result.participant().participantId(),
                result.participant().ready(),
                result.participant().connected(),
                result.participant().submittedCurrentAction());
        GetBattleSnapshotResponse.SafeOpponent opponent = new GetBattleSnapshotResponse.SafeOpponent(
                result.opponent().participantId(),
                result.opponent().alias(),
                result.opponent().avatarId(),
                result.opponent().ready(),
                result.opponent().connected());
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(new GetBattleSnapshotResponse(
                        result.battleId(),
                        GetBattleSnapshotResponse.State.valueOf(result.state().name()),
                        result.sequence(),
                        result.deadline(),
                        participant,
                        opponent));
    }
}
