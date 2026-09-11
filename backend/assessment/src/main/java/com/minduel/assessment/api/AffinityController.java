package com.minduel.assessment.api;

import com.minduel.assessment.api.model.GetAffinitySummaryRequest;
import com.minduel.assessment.api.model.GetAffinitySummaryResponse;
import com.minduel.assessment.application.ActorContext;
import com.minduel.assessment.application.ActorContextResolver;
import com.minduel.assessment.application.GetAffinitySummaryQuery;
import com.minduel.assessment.application.GetAffinitySummaryResult;
import com.minduel.assessment.application.GetAffinitySummaryUseCase;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/affinity")
public final class AffinityController {
    private final GetAffinitySummaryUseCase getSummary;
    private final ActorContextResolver actorContexts;

    public AffinityController(GetAffinitySummaryUseCase getSummary, ActorContextResolver actorContexts) {
        this.getSummary = getSummary;
        this.actorContexts = actorContexts;
    }

    @GetMapping("/summary")
    public ResponseEntity<GetAffinitySummaryResponse> getAffinitySummary(
            @RequestParam("language") GetAffinitySummaryRequest.Language language,
            @RequestHeader(value = "X-Correlation-Id", required = false) String clientCorrelationId) {
        ActorContext actor = actorContexts.resolve(Optional.ofNullable(clientCorrelationId));
        GetAffinitySummaryRequest request = new GetAffinitySummaryRequest(language);
        GetAffinitySummaryResult result = getSummary.get(
                new GetAffinitySummaryQuery(GetAffinitySummaryQuery.Language.valueOf(
                        request.language().name())),
                actor);
        GetAffinitySummaryResponse response = new GetAffinitySummaryResponse(
                result.vectorVersionId(),
                result.summarySections().stream()
                        .map(section -> new GetAffinitySummaryResponse.SummarySection(
                                section.id(), section.title(), section.body()))
                        .toList(),
                GetAffinitySummaryResponse.ConfidenceBand.valueOf(
                        result.confidenceBand().name()),
                result.qualityNotice(),
                result.matchingUse(),
                result.retakeAllowedAt());
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(response);
    }
}
