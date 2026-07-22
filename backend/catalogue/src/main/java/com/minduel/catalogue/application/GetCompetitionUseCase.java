package com.minduel.catalogue.application;

import com.minduel.catalogue.domain.CompetitionLocalisation;
import com.minduel.catalogue.domain.CompetitionLocalisationRepository;
import com.minduel.catalogue.domain.CompetitionQuestion;
import com.minduel.catalogue.domain.CompetitionQuestionRepository;
import com.minduel.catalogue.domain.CompetitionVersion;
import com.minduel.catalogue.domain.CompetitionVersionRepository;
import com.minduel.catalogue.domain.ContentLifecycle;
import com.minduel.catalogue.domain.QuestionVersion;
import com.minduel.catalogue.domain.QuestionVersionRepository;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Returns one authorised {@link ContentLifecycle#ACTIVE} competition version in the requested
 * language. Stale, suspended, retired or language-mismatched content is rejected (KB §13).
 */
@Service
public class GetCompetitionUseCase {
    public static final int MIN_ELIGIBLE_QUESTIONS_FOR_JOIN = 10;

    private final CompetitionVersionRepository versions;
    private final CompetitionLocalisationRepository localisations;
    private final CompetitionQuestionRepository competitionQuestions;
    private final QuestionVersionRepository questionVersions;

    public GetCompetitionUseCase(
            CompetitionVersionRepository versions,
            CompetitionLocalisationRepository localisations,
            CompetitionQuestionRepository competitionQuestions,
            QuestionVersionRepository questionVersions) {
        this.versions = Objects.requireNonNull(versions, "versions");
        this.localisations = Objects.requireNonNull(localisations, "localisations");
        this.competitionQuestions = Objects.requireNonNull(competitionQuestions, "competitionQuestions");
        this.questionVersions = Objects.requireNonNull(questionVersions, "questionVersions");
    }

    public GetCompetitionResult get(GetCompetitionQuery query, ActorContext actor) {
        if (query == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Competition get context is required");
        }
        if (actor.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        GetCompetitionResult result = getActiveLocalized(query, actor);
        if (result == null
                || !query.versionId().equals(result.id())
                || result.version() < 1
                || result.title() == null
                || result.title().isBlank()
                || result.activityBucket() == null) {
            throw new StateConflictException();
        }
        return result;
    }

    @Transactional(readOnly = true)
    public GetCompetitionResult getActiveLocalized(GetCompetitionQuery query, ActorContext actor) {
        Objects.requireNonNull(query, "query");
        Objects.requireNonNull(actor, "actor");

        CompetitionVersion version = versions
                .findById(query.versionId())
                .orElseThrow(ObjectForbiddenException::new);

        if (version.stage() != ContentLifecycle.ACTIVE) {
            // Suspended, retired, draft or review content is not participant-visible.
            throw new ObjectForbiddenException();
        }
        if (!query.language().name().equals(version.language())) {
            throw new ObjectForbiddenException();
        }
        if (SearchCompetitionsUseCase.RESTRICTED_SAFETY_CLASSES.contains(
                version.safetyClass().toUpperCase(Locale.ROOT))) {
            throw new ObjectForbiddenException();
        }

        CompetitionLocalisation localisation = localisations
                .findByVersion(version.id())
                .orElseThrow(ObjectForbiddenException::new);

        int eligibleQuestions = countEligibleActiveQuestions(version);
        boolean joinable = eligibleQuestions >= MIN_ELIGIBLE_QUESTIONS_FOR_JOIN;
        GetCompetitionResult.ActivityBucket bucket = mapActivity(eligibleQuestions);

        return new GetCompetitionResult(
                version.id(),
                version.competitionId(),
                version.version(),
                localisation.title(),
                localisation.description(),
                localisation.examples(),
                mapDifficulty(version.difficulty()),
                version.durationMinutes(),
                localisation.warnings(),
                bucket,
                joinable);
    }

    private int countEligibleActiveQuestions(CompetitionVersion competitionVersion) {
        List<CompetitionQuestion> membership =
                competitionQuestions.findByCompetitionVersion(competitionVersion.id());
        int count = 0;
        for (CompetitionQuestion link : membership) {
            QuestionVersion question = questionVersions.findById(link.questionVersionId()).orElse(null);
            if (question == null) {
                continue;
            }
            if (question.stage() != ContentLifecycle.ACTIVE) {
                continue;
            }
            if (!question.language().equals(competitionVersion.language())) {
                continue;
            }
            count++;
        }
        return count;
    }

    private static GetCompetitionResult.Difficulty mapDifficulty(String raw) {
        if (raw == null) {
            return GetCompetitionResult.Difficulty.INTERMEDIATE;
        }
        return switch (raw.strip().toUpperCase(Locale.ROOT)) {
            case "BEGINNER", "EASY", "LOW" -> GetCompetitionResult.Difficulty.BEGINNER;
            case "ADVANCED", "HARD", "HIGH" -> GetCompetitionResult.Difficulty.ADVANCED;
            default -> GetCompetitionResult.Difficulty.INTERMEDIATE;
        };
    }

    private static GetCompetitionResult.ActivityBucket mapActivity(int eligibleQuestions) {
        if (eligibleQuestions < 10) {
            return GetCompetitionResult.ActivityBucket.QUIET;
        }
        if (eligibleQuestions < 30) {
            return GetCompetitionResult.ActivityBucket.MODERATE;
        }
        return GetCompetitionResult.ActivityBucket.ACTIVE;
    }
}
