package com.minduel.safety.application;

import com.minduel.safety.domain.ModerationCase;
import com.minduel.safety.domain.ModerationCase.Priority;
import com.minduel.safety.domain.ModerationCaseRepository;
import com.minduel.safety.domain.PairExclusion;
import com.minduel.safety.domain.PairExclusionRepository;
import com.minduel.safety.domain.Report;
import com.minduel.safety.domain.ReportReason;
import com.minduel.safety.domain.ReportRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates a safety report with optional mutual block (KB §15).
 *
 * <p>Validates reporter, target and authorised battle/history/profile context; encrypts optional
 * notes; creates the report and optional pair exclusion atomically (block opens a moderation case
 * as the exclusion source).
 */
@Service
public final class CreateReportUseCaseImpl implements CreateReportUseCase {
    private final ReportRepository reports;
    private final PairExclusionRepository pairExclusions;
    private final ModerationCaseRepository cases;
    private final ReportContextPort contexts;
    private final SensitiveNoteCipher noteCipher;
    private final ReportRateLimitService rateLimits;
    private final FalseReportAbuseGuard abuseGuard;
    private final Clock clock;
    private final Map<String, CreateReportResult> idempotency = new ConcurrentHashMap<>();

    public CreateReportUseCaseImpl(
            ReportRepository reports,
            PairExclusionRepository pairExclusions,
            ModerationCaseRepository cases,
            ReportContextPort contexts,
            SensitiveNoteCipher noteCipher,
            Clock clock) {
        this(
                reports,
                pairExclusions,
                cases,
                contexts,
                noteCipher,
                new ReportRateLimitService(clock),
                new FalseReportAbuseGuard(clock),
                clock);
    }

    public CreateReportUseCaseImpl(
            ReportRepository reports,
            PairExclusionRepository pairExclusions,
            ModerationCaseRepository cases,
            ReportContextPort contexts,
            SensitiveNoteCipher noteCipher,
            ReportRateLimitService rateLimits,
            FalseReportAbuseGuard abuseGuard,
            Clock clock) {
        this.reports = Objects.requireNonNull(reports, "reports");
        this.pairExclusions = Objects.requireNonNull(pairExclusions, "pairExclusions");
        this.cases = Objects.requireNonNull(cases, "cases");
        this.contexts = Objects.requireNonNull(contexts, "contexts");
        this.noteCipher = Objects.requireNonNull(noteCipher, "noteCipher");
        this.rateLimits = Objects.requireNonNull(rateLimits, "rateLimits");
        this.abuseGuard = Objects.requireNonNull(abuseGuard, "abuseGuard");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    @Transactional
    public CreateReportResult createForOwnedContextIdempotently(
            CreateReportCommand command, ActorContext actor) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(actor, "actor");
        UUID reporterAccountId = actor.accountId().orElseThrow(AuthenticationFailureException::new);

        String idemKey = reporterAccountId + ":" + command.idempotencyKey();
        CreateReportResult cached = idempotency.get(idemKey);
        if (cached != null) {
            return cached;
        }

        ReportReason reason = ReportReason.fromCode(command.reasonCode());
        UUID targetAccountId = contexts
                .resolveTargetAccountId(command.targetParticipantId())
                .orElseThrow(ObjectForbiddenException::new);

        if (reporterAccountId.equals(targetAccountId)) {
            throw new IllegalArgumentException("A participant cannot report themselves");
        }

        authoriseContext(command, reporterAccountId, targetAccountId);

        try {
            rateLimits.requireAllowedAndRecord(reporterAccountId, reason);
        } catch (ReportRateLimitedException ex) {
            abuseGuard.onRateLimitDenied(reporterAccountId, rateLimits.pathFor(reason));
            throw ex;
        }

        Instant now = clock.instant();
        byte[] noteCiphertext =
                command.note() == null || command.note().isBlank()
                        ? null
                        : noteCipher.encrypt(command.note());

        Report report = reports.submit(new Report(
                UUID.randomUUID(),
                reporterAccountId,
                targetAccountId,
                command.battleId(),
                reason.code(),
                noteCiphertext,
                "LOW",
                "SUBMITTED",
                now));

        UUID blockId = null;
        if (command.blockAlso()) {
            ModerationCase opened = cases.open(ModerationCase.open(
                    UUID.randomUUID(),
                    report.id(),
                    Priority.MEDIUM,
                    now,
                    now.plus(Duration.ofHours(24))));
            PairExclusion exclusion = pairExclusions.record(PairExclusion.ordered(
                    UUID.randomUUID(),
                    reporterAccountId,
                    targetAccountId,
                    opened.id(),
                    true,
                    now,
                    null));
            blockId = exclusion.id();
        }

        CreateReportResult result = new CreateReportResult(
                report.id(),
                CreateReportResult.Status.SUBMITTED,
                OffsetDateTime.ofInstant(now, ZoneOffset.UTC),
                blockId);
        idempotency.put(idemKey, result);
        return result;
    }

    private void authoriseContext(
            CreateReportCommand command, UUID reporterAccountId, UUID targetAccountId) {
        boolean allowed =
                switch (command.contextType()) {
                    case BATTLE -> contexts.canReportInBattle(
                            reporterAccountId, command.battleId(), targetAccountId);
                    case HISTORY -> contexts.canReportInHistory(
                            reporterAccountId, command.battleId(), targetAccountId);
                    case PROFILE -> contexts.canReportProfile(reporterAccountId, targetAccountId);
                };
        if (!allowed) {
            throw new ObjectForbiddenException();
        }
    }
}
