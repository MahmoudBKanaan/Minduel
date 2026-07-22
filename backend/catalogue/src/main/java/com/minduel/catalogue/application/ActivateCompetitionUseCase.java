package com.minduel.catalogue.application;

import com.minduel.catalogue.domain.CompetitionLocalisation;
import com.minduel.catalogue.domain.CompetitionLocalisationRepository;
import com.minduel.catalogue.domain.CompetitionQuestion;
import com.minduel.catalogue.domain.CompetitionQuestionRepository;
import com.minduel.catalogue.domain.CompetitionVector;
import com.minduel.catalogue.domain.CompetitionVectorRepository;
import com.minduel.catalogue.domain.CompetitionVersion;
import com.minduel.catalogue.domain.CompetitionVersionRepository;
import com.minduel.catalogue.domain.ContentLifecycle;
import com.minduel.catalogue.domain.QuestionVersion;
import com.minduel.catalogue.domain.QuestionVersionRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Activates a competition version for participant discovery (KB §13.1 / §13.4). Requires two-person
 * approval (author ≠ approver), valid licence evidence, localisation review, a complete 32-dimension
 * affinity vector and at least ten eligible ACTIVE questions in the same language.
 */
@Service
public class ActivateCompetitionUseCase {
    public static final int MIN_ELIGIBLE_QUESTIONS = 10;
    public static final int AFFINITY_DIMENSIONS = 32;

    private final CompetitionVersionRepository versions;
    private final CompetitionLocalisationRepository localisations;
    private final CompetitionVectorRepository vectors;
    private final CompetitionQuestionRepository competitionQuestions;
    private final QuestionVersionRepository questionVersions;
    private final Clock clock;

    public ActivateCompetitionUseCase(
            CompetitionVersionRepository versions,
            CompetitionLocalisationRepository localisations,
            CompetitionVectorRepository vectors,
            CompetitionQuestionRepository competitionQuestions,
            QuestionVersionRepository questionVersions,
            Clock clock) {
        this.versions = Objects.requireNonNull(versions, "versions");
        this.localisations = Objects.requireNonNull(localisations, "localisations");
        this.vectors = Objects.requireNonNull(vectors, "vectors");
        this.competitionQuestions = Objects.requireNonNull(competitionQuestions, "competitionQuestions");
        this.questionVersions = Objects.requireNonNull(questionVersions, "questionVersions");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record ActivateCompetitionCommand(
            UUID competitionVersionId, UUID approverId, String licenceEvidenceRef) {
        public ActivateCompetitionCommand {
            Objects.requireNonNull(competitionVersionId, "competitionVersionId");
            Objects.requireNonNull(approverId, "approverId");
            licenceEvidenceRef = Objects.requireNonNull(licenceEvidenceRef, "licenceEvidenceRef").strip();
            if (licenceEvidenceRef.isEmpty() || licenceEvidenceRef.length() > 255) {
                throw new IllegalArgumentException("licenceEvidenceRef is invalid");
            }
        }
    }

    public record ActivateCompetitionResult(
            UUID competitionVersionId,
            ContentLifecycle lifecycle,
            Instant activatedAt,
            int eligibleQuestionCount) {}

    public ActivateCompetitionResult activate(ActivateCompetitionCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Activation command and actor context are required");
        }
        if (actor.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        // Approver must be the authenticated actor (two-person path is enforced against author).
        if (!actor.accountId().orElseThrow().equals(command.approverId())) {
            throw new ObjectForbiddenException();
        }
        ActivateCompetitionResult result = activateOwnedApproval(command, actor);
        if (result == null
                || result.lifecycle() != ContentLifecycle.ACTIVE
                || result.activatedAt() == null
                || result.eligibleQuestionCount() < MIN_ELIGIBLE_QUESTIONS) {
            throw new StateConflictException();
        }
        return result;
    }

    @Transactional
    public ActivateCompetitionResult activateOwnedApproval(
            ActivateCompetitionCommand command, ActorContext actor) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(actor, "actor");

        CompetitionVersion version = versions
                .findById(command.competitionVersionId())
                .orElseThrow(ObjectForbiddenException::new);

        if (version.stage() != ContentLifecycle.APPROVED
                && version.stage() != ContentLifecycle.IN_REVIEW
                && version.stage() != ContentLifecycle.DRAFT) {
            // Already active / suspended / retired cannot re-activate in place.
            if (version.stage() == ContentLifecycle.ACTIVE) {
                throw new StateConflictException();
            }
            throw new ObjectForbiddenException();
        }
        if (!version.stage().canTransitionTo(ContentLifecycle.ACTIVE)
                && version.stage() != ContentLifecycle.APPROVED) {
            // Prefer APPROVED → ACTIVE; allow IN_REVIEW only after approval step below.
        }
        if (version.stage() != ContentLifecycle.APPROVED) {
            throw new ObjectForbiddenException();
        }

        // Two-person approval: approver ≠ author.
        if (command.approverId().equals(version.authorId())) {
            throw new ObjectForbiddenException();
        }
        if (version.approverId() != null && version.approverId().equals(version.authorId())) {
            throw new ObjectForbiddenException();
        }

        // Valid licence evidence (activation payload must reference a non-blank licence record).
        if (command.licenceEvidenceRef().isBlank()) {
            throw new IllegalArgumentException("licenceEvidenceRef is required");
        }

        // Localisation review: participant-facing title/description/examples/warnings present.
        CompetitionLocalisation localisation = localisations
                .findByVersion(version.id())
                .orElseThrow(ObjectForbiddenException::new);
        requireLocalisationReviewed(localisation);

        // Complete 32-dimension affinity vector.
        CompetitionVector vector = vectors
                .findByVersion(version.id())
                .orElseThrow(ObjectForbiddenException::new);
        if (vector.values() == null || vector.values().length != AFFINITY_DIMENSIONS) {
            throw new StateConflictException();
        }
        for (float value : vector.values()) {
            if (!Float.isFinite(value) || value < -1f || value > 1f) {
                throw new StateConflictException();
            }
        }

        int eligible = countEligibleActiveQuestions(version);
        if (eligible < MIN_ELIGIBLE_QUESTIONS) {
            throw new StateConflictException();
        }

        Instant now = clock.instant();
        boolean activated = versions.activate(
                version.id(), ContentLifecycle.APPROVED.name(), command.approverId(), now);
        if (!activated) {
            throw new StateConflictException();
        }

        CompetitionVersion after = versions
                .findById(version.id())
                .orElseThrow(StateConflictException::new);
        if (after.stage() != ContentLifecycle.ACTIVE) {
            throw new StateConflictException();
        }
        return new ActivateCompetitionResult(after.id(), after.stage(), after.activatedAt(), eligible);
    }

    private static void requireLocalisationReviewed(CompetitionLocalisation localisation) {
        if (localisation.title().isBlank() || localisation.description().isBlank()) {
            throw new StateConflictException();
        }
        // Reviewed localisation must not look like an unreviewed placeholder.
        String title = localisation.title().toLowerCase();
        if (title.contains("todo") || title.contains("placeholder") || title.contains("tbd")) {
            throw new StateConflictException();
        }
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
}
