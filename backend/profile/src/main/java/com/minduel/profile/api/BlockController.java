package com.minduel.profile.api;

import com.minduel.profile.api.model.CreateBlockRequest;
import com.minduel.profile.api.model.CreateBlockResponse;
import com.minduel.profile.api.model.DeleteBlockRequest;
import com.minduel.profile.api.model.DeleteBlockResponse;
import com.minduel.profile.application.ActorContext;
import com.minduel.profile.application.ActorContextResolver;
import com.minduel.profile.application.CreateBlockCommand;
import com.minduel.profile.application.CreateBlockResult;
import com.minduel.profile.application.CreateBlockUseCase;
import com.minduel.profile.application.DeleteBlockCommand;
import com.minduel.profile.application.DeleteBlockResult;
import com.minduel.profile.application.RemoveBlockUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/blocks")
@Validated
public final class BlockController {
    private final CreateBlockUseCase createBlock;
    private final RemoveBlockUseCase removeBlock;
    private final ActorContextResolver actorContexts;

    public BlockController(
            CreateBlockUseCase createBlock, RemoveBlockUseCase removeBlock, ActorContextResolver actorContexts) {
        this.createBlock = createBlock;
        this.removeBlock = removeBlock;
        this.actorContexts = actorContexts;
    }

    @PostMapping
    public ResponseEntity<CreateBlockResponse> createBlock(
            @Valid @RequestBody CreateBlockRequest request,
            @RequestHeader("Idempotency-Key")
                    @Size(min = 16, max = 128)
                    @Pattern(regexp = "^[A-Za-z0-9._~-]+$")
                    String idempotencyKey,
            @RequestHeader(value = "X-Correlation-Id", required = false) String clientCorrelationId) {
        ActorContext actor = actorContexts.resolve(Optional.ofNullable(clientCorrelationId));
        CreateBlockResult result = createBlock.create(
                new CreateBlockCommand(
                        request.targetParticipantId(),
                        CreateBlockCommand.ContextType.valueOf(request.contextType().name()),
                        request.contextId(),
                        idempotencyKey),
                actor);
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(new CreateBlockResponse(result.blockId(), result.createdAt(), result.active()));
    }

    @DeleteMapping("/{blockId}")
    public ResponseEntity<DeleteBlockResponse> deleteBlock(
            @PathVariable UUID blockId,
            @RequestHeader("Idempotency-Key")
                    @Size(min = 16, max = 128)
                    @Pattern(regexp = "^[A-Za-z0-9._~-]+$")
                    String idempotencyKey,
            @RequestHeader(value = "X-Correlation-Id", required = false) String clientCorrelationId) {
        ActorContext actor = actorContexts.resolve(Optional.ofNullable(clientCorrelationId));
        DeleteBlockRequest request = new DeleteBlockRequest(blockId);
        DeleteBlockResult result = removeBlock.remove(
                new DeleteBlockCommand(request.blockId(), idempotencyKey), actor);
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(new DeleteBlockResponse(result.removed()));
    }
}
