package com.minduel.battle.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record GetBattleSnapshotRequest(
        @NotNull UUID battleId, @Min(0) Long afterSequence) {}
