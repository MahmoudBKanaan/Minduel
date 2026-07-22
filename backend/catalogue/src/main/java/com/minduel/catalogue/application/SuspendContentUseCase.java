package com.minduel.catalogue.application;

import com.minduel.catalogue.application.port.CatalogueCacheInvalidationPort;
import com.minduel.catalogue.domain.CompetitionVersion;
import com.minduel.catalogue.domain.CompetitionVersionRepository;
import com.minduel.catalogue.domain.ContentLifecycle;
import com.minduel.catalogue.domain.QuestionVersion;
import com.minduel.catalogue.domain.QuestionVersionRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Emergency content suspension (KB §13.1 / FR-045): immediately prevents new recommendation and
 * question selection by moving ACTIVE → SUSPENDED while preserving historical version rows for
 * battle references.
 */
@Service
public class SuspendContentUseCase {
    public enum ContentKind {
        COMPETITION_VERSION,
        QUESTION_VERSION
    }

    private final CompetitionVersionRepository competitionVersions;
    private final QuestionVersionRepository questionVersions;
    private final CatalogueCacheInvalidationPort cacheInvalidation;
    private final Clock clock;

    public SuspendContentUseCase(
            CompetitionVersionRepository competitionVersions,
            QuestionVersionRepository questionVersions,
            CatalogueCacheInvalidationPort cacheInvalidation,
            Clock clock) {
        this.competitionVersions = Objects.requireNonNull(competitionVersions, "competitionVersions");
        this.questionVersions = Objects.requireNonNull(questionVersions, "questionVersions");
        this.cacheInvalidation = Objects.requireNonNull(cacheInvalidation, "cacheInvalidation");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record SuspendContentCommand(ContentKind kind, UUID contentVersionId, String reason) {
        public SuspendContentCommand {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(contentVersionId, "contentVersionId");
            reason = Objects.requireNonNull(reason, "reason").strip();
            if (reason.isEmpty() || reason.length() > 500) {
                throw new IllegalArgumentException("reason is invalid");
            }
        }
    }

    public record SuspendContentResult(
            ContentKind kind,
            UUID contentVersionId,
            ContentLifecycle lifecycle,
            Instant suspendedAt,
            String contentHash) {}

    public SuspendContentResult suspend(SuspendContentCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Suspend command and actor context are required");
        }
        if (actor.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        SuspendContentResult result = suspendOwnedContent(command, actor);
        if (result == null
                || result.lifecycle() != ContentLifecycle.SUSPENDED
                || result.contentHash() == null
                || result.contentHash().isBlank()) {
            throw new StateConflictException();
        }
        return result;
    }

    @Transactional
    public SuspendContentResult suspendOwnedContent(SuspendContentCommand command, ActorContext actor) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(actor, "actor");
        Instant now = clock.instant();

        return switch (command.kind()) {
            case COMPETITION_VERSION -> suspendCompetition(command.contentVersionId(), now);
            case QUESTION_VERSION -> suspendQuestion(command.contentVersionId(), now);
        };
    }

    private SuspendContentResult suspendCompetition(UUID versionId, Instant now) {
        CompetitionVersion version =
                competitionVersions.findById(versionId).orElseThrow(ObjectForbiddenException::new);
        if (version.stage() == ContentLifecycle.SUSPENDED) {
            // Idempotent: already suspended; historical references remain.
            return new SuspendContentResult(
                    ContentKind.COMPETITION_VERSION,
                    version.id(),
                    ContentLifecycle.SUSPENDED,
                    now,
                    version.contentHash());
        }
        if (version.stage() != ContentLifecycle.ACTIVE) {
            throw new ObjectForbiddenException();
        }
        boolean updated =
                competitionVersions.suspend(version.id(), ContentLifecycle.ACTIVE.name());
        if (!updated) {
            throw new StateConflictException();
        }
        CompetitionVersion after =
                competitionVersions.findById(version.id()).orElseThrow(StateConflictException::new);
        if (after.stage() != ContentLifecycle.SUSPENDED) {
            throw new StateConflictException();
        }
        // Row still present for historical battle references; only lifecycle changed.
        invalidateCaches("competition:" + after.id(), after.contentHash());
        return new SuspendContentResult(
                ContentKind.COMPETITION_VERSION,
                after.id(),
                after.stage(),
                now,
                after.contentHash());
    }

    private SuspendContentResult suspendQuestion(UUID versionId, Instant now) {
        QuestionVersion version =
                questionVersions.findById(versionId).orElseThrow(ObjectForbiddenException::new);
        if (version.stage() == ContentLifecycle.SUSPENDED) {
            return new SuspendContentResult(
                    ContentKind.QUESTION_VERSION,
                    version.id(),
                    ContentLifecycle.SUSPENDED,
                    now,
                    version.contentHash());
        }
        if (version.stage() != ContentLifecycle.ACTIVE) {
            throw new ObjectForbiddenException();
        }
        boolean updated = questionVersions.suspend(version.id(), ContentLifecycle.ACTIVE.name());
        if (!updated) {
            throw new StateConflictException();
        }
        QuestionVersion after =
                questionVersions.findById(version.id()).orElseThrow(StateConflictException::new);
        if (after.stage() != ContentLifecycle.SUSPENDED) {
            throw new StateConflictException();
        }
        invalidateCaches("question:" + after.id(), after.contentHash());
        return new SuspendContentResult(
                ContentKind.QUESTION_VERSION, after.id(), after.stage(), now, after.contentHash());
    }

    private void invalidateCaches(String catalogueVersion, String contentHash) {
        cacheInvalidation.invalidateAndroidCatalogueCaches(catalogueVersion, contentHash);
        cacheInvalidation.invalidateAdminCatalogueCaches(catalogueVersion, contentHash);
    }
}
