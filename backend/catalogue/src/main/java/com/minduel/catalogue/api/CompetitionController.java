package com.minduel.catalogue.api;

import com.minduel.catalogue.api.model.GetCompetitionResponse;
import com.minduel.catalogue.api.model.ListCompetitionsRequest;
import com.minduel.catalogue.api.model.ListCompetitionsResponse;
import com.minduel.catalogue.application.ActorContext;
import com.minduel.catalogue.application.ActorContextResolver;
import com.minduel.catalogue.application.GetCompetitionQuery;
import com.minduel.catalogue.application.GetCompetitionResult;
import com.minduel.catalogue.application.GetCompetitionUseCase;
import com.minduel.catalogue.application.ListCompetitionsQuery;
import com.minduel.catalogue.application.ListCompetitionsResult;
import com.minduel.catalogue.application.SearchCompetitionsUseCase;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/competitions")
public final class CompetitionController {
    private final SearchCompetitionsUseCase search;
    private final ActorContextResolver actors;
    private final GetCompetitionUseCase getCompetition;

    public CompetitionController(
            SearchCompetitionsUseCase search, GetCompetitionUseCase getCompetition, ActorContextResolver actors) {
        this.search = search;
        this.getCompetition = getCompetition;
        this.actors = actors;
    }

    @GetMapping
    public ResponseEntity<ListCompetitionsResponse> list(
            @RequestParam("language") ListCompetitionsRequest.Language language,
            @RequestParam(value = "cursor", required = false) String cursor,
            @RequestParam(value = "limit", defaultValue = "20") int limit,
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "categories", defaultValue = "") List<String> categories,
            @RequestParam(value = "difficulty", required = false) ListCompetitionsRequest.Difficulty difficulty,
            @RequestParam(value = "warningsExcluded", defaultValue = "") List<String> warningsExcluded,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        ActorContext actor = actors.resolve(Optional.ofNullable(correlationId));
        ListCompetitionsRequest request =
                new ListCompetitionsRequest(language, cursor, limit, search, categories, difficulty, warningsExcluded);
        ListCompetitionsResult result = this.search.search(
                new ListCompetitionsQuery(
                        ListCompetitionsQuery.Language.valueOf(
                                request.language().name()),
                        request.cursor(),
                        request.limit(),
                        request.search(),
                        request.categories(),
                        request.difficulty() == null
                                ? null
                                : ListCompetitionsQuery.Difficulty.valueOf(
                                        request.difficulty().name()),
                        request.warningsExcluded()),
                actor);
        ListCompetitionsResponse response = new ListCompetitionsResponse(
                result.items().stream()
                        .map(i -> new ListCompetitionsResponse.Item(
                                i.competitionId(),
                                i.competitionVersionId(),
                                i.title(),
                                i.summary(),
                                i.category(),
                                ListCompetitionsResponse.Difficulty.valueOf(
                                        i.difficulty().name()),
                                i.warnings()))
                        .toList(),
                result.nextCursor(),
                ListCompetitionsResponse.ActivityBucket.valueOf(
                        result.activityBucket().name()));
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(response);
    }

    @GetMapping("/{competitionVersionId}")
    public ResponseEntity<GetCompetitionResponse> get(
            @PathVariable("competitionVersionId") UUID competitionVersionId,
            @RequestParam("language") GetCompetitionQuery.Language language,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        ActorContext a = actors.resolve(Optional.ofNullable(correlationId));
        GetCompetitionResult r = getCompetition.get(new GetCompetitionQuery(competitionVersionId, language), a);
        return ResponseEntity.ok()
                .header("X-Correlation-Id", a.correlationId().toString())
                .body(new GetCompetitionResponse(
                        r.id(),
                        r.conceptualId(),
                        r.version(),
                        r.title(),
                        r.description(),
                        r.examples(),
                        GetCompetitionResponse.Difficulty.valueOf(r.difficulty().name()),
                        r.duration(),
                        r.warnings(),
                        GetCompetitionResponse.ActivityBucket.valueOf(
                                r.activityBucket().name()),
                        r.joinable()));
    }
}
