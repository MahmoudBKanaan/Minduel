package com.minduel.assessment.api;

import com.minduel.assessment.api.model.CompleteAssessmentRequest;
import com.minduel.assessment.api.model.CompleteAssessmentResponse;
import com.minduel.assessment.api.model.GetAssessmentRequest;
import com.minduel.assessment.api.model.GetAssessmentResponse;
import com.minduel.assessment.api.model.SaveAssessmentResponseRequest;
import com.minduel.assessment.api.model.SaveAssessmentResponseResponse;
import com.minduel.assessment.application.ActorContext;
import com.minduel.assessment.application.ActorContextResolver;
import com.minduel.assessment.application.CompleteAssessmentCommand;
import com.minduel.assessment.application.CompleteAssessmentResult;
import com.minduel.assessment.application.CompleteAssessmentUseCase;
import com.minduel.assessment.application.GetAssessmentQuery;
import com.minduel.assessment.application.GetAssessmentResult;
import com.minduel.assessment.application.GetCurrentAssessmentUseCase;
import com.minduel.assessment.application.SaveAssessmentResponseCommand;
import com.minduel.assessment.application.SaveAssessmentResponseResult;
import com.minduel.assessment.application.SaveAssessmentResponseUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/assessment")
@Validated
public class AssessmentController {
    private final GetCurrentAssessmentUseCase getAssessment;
    private final SaveAssessmentResponseUseCase saveResponse;
    private final CompleteAssessmentUseCase completeAssessment;
    private final ActorContextResolver actorContexts;

    public AssessmentController(
            GetCurrentAssessmentUseCase getAssessment,
            SaveAssessmentResponseUseCase saveResponse,
            CompleteAssessmentUseCase completeAssessment,
            ActorContextResolver actorContexts) {
        this.getAssessment = getAssessment;
        this.saveResponse = saveResponse;
        this.completeAssessment = completeAssessment;
        this.actorContexts = actorContexts;
    }

    @PostMapping("/complete")
    public ResponseEntity<CompleteAssessmentResponse> completeAssessment(
            @Valid @RequestBody CompleteAssessmentRequest request,
            @RequestHeader("Idempotency-Key") @Size(min = 16, max = 128) @Pattern(regexp = "^[A-Za-z0-9._~-]+$") String idempotencyKey,
            @RequestHeader(value = "X-Correlation-Id", required = false) String clientCorrelationId) {
        ActorContext actor = actorContexts.resolve(Optional.ofNullable(clientCorrelationId));
        CompleteAssessmentResult result = completeAssessment.complete(
                CompleteAssessmentCommand.of(request.assessmentVersionId(), request.expectedRevision(), idempotencyKey),
                actor);
        CompleteAssessmentResponse response = new CompleteAssessmentResponse(
                result.vectorVersionId(),
                CompleteAssessmentResponse.QualityState.valueOf(
                        result.qualityState().name()),
                result.completedAt(),
                result.matchingEligible());
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(response);
    }

    @GetMapping("/current")
    public ResponseEntity<GetAssessmentResponse> getAssessment(
            @RequestParam("language") GetAssessmentRequest.Language language,
            @RequestHeader(value = "X-Correlation-Id", required = false) String clientCorrelationId) {
        ActorContext actor = actorContexts.resolve(Optional.ofNullable(clientCorrelationId));
        GetAssessmentRequest request = new GetAssessmentRequest(language);
        GetAssessmentResult result = getAssessment.get(
                new GetAssessmentQuery(
                        GetAssessmentQuery.Language.valueOf(request.language().name())),
                actor);
        GetAssessmentResponse response = new GetAssessmentResponse(
                result.assessmentVersionId(),
                result.totalItems(),
                new GetAssessmentResponse.Progress(
                        result.progress().answeredItems(),
                        result.progress().nextOrder(),
                        result.progress().complete(), result.progress().serverRevision(),
                        result.progress().batchStartOrder(), result.progress().batchEndOrder(), result.progress().gameReady()),
                result.items().stream()
                        .map(item -> new GetAssessmentResponse.Item(
                                item.id(), item.order(), item.wording(), item.optionA(), item.optionB(),
                                item.dimensionId(), item.savedAnswer(), item.contentLanguage()))
                        .toList());
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(response);
    }

    @PutMapping("/responses/{itemId}")
    @org.springframework.transaction.annotation.Transactional
    public ResponseEntity<SaveAssessmentResponseResponse> saveAssessmentResponse(
            @PathVariable("itemId") UUID itemId,
            @Valid @RequestBody SaveAssessmentResponseRequest body,
            @RequestHeader("Idempotency-Key") @Size(min = 16, max = 128) @Pattern(regexp = "^[A-Za-z0-9._~-]+$") String idempotencyKey,
            @RequestHeader(value = "X-Correlation-Id", required = false) String clientCorrelationId) {
        ActorContext actor = actorContexts.resolve(Optional.ofNullable(clientCorrelationId));
        SaveAssessmentResponseRequest request = new SaveAssessmentResponseRequest(
                itemId, body.assessmentVersionId(), body.answer(), body.clientRevision());
        SaveAssessmentResponseResult result = saveResponse.save(
                new SaveAssessmentResponseCommand(
                        request.itemId(),
                        request.assessmentVersionId(),
                        request.answer(),
                        request.clientRevision(),
                        idempotencyKey),
                actor);
        if (result.progress().complete()) {
            // The final answer and derived profile commit together, even if the phone
            // disconnects before it can issue the optional completion request.
            completeAssessment.complete(CompleteAssessmentCommand.of(
                    request.assessmentVersionId(), result.serverRevision(), idempotencyKey), actor);
        }
        SaveAssessmentResponseResponse response = new SaveAssessmentResponseResponse(
                result.itemId(),
                result.answer(),
                result.savedAt(),
                result.serverRevision(),
                new SaveAssessmentResponseResponse.Progress(
                        result.progress().answeredItems(),
                        result.progress().nextOrder(),
                        result.progress().complete(), result.progress().batchStartOrder(),
                        result.progress().batchEndOrder(), result.progress().gameReady()));
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(response);
    }
}
