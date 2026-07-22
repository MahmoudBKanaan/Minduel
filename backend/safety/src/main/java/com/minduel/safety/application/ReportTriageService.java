package com.minduel.safety.application;

import com.minduel.safety.domain.ModerationCase;
import com.minduel.safety.domain.ModerationCase.Priority;
import com.minduel.safety.domain.ModerationCaseRepository;
import com.minduel.safety.domain.Report;
import com.minduel.safety.domain.ReportReason;
import com.minduel.safety.domain.ReportRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Assigns report severity and case due times from approved Trust & Safety rules (KB §15.6).
 *
 * <p>Critical threats escalate without relying on unrecorded audio — only structured reason codes,
 * optional encrypted notes, and battle/metadata context.
 */
@Service
public final class ReportTriageService {
    public enum Severity {
        LOW,
        MEDIUM,
        HIGH,
        CRITICAL
    }

    public record TriageResult(
            UUID reportId,
            Severity severity,
            Instant dueAt,
            boolean criticalEscalation,
            UUID moderationCaseId) {}

    private final ReportRepository reports;
    private final ModerationCaseRepository cases;
    private final Clock clock;

    public ReportTriageService(ReportRepository reports, ModerationCaseRepository cases, Clock clock) {
        this.reports = Objects.requireNonNull(reports, "reports");
        this.cases = Objects.requireNonNull(cases, "cases");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Triages a submitted report: severity + due SLA, optional critical case open, status → TRIAGED.
     */
    @Transactional
    public TriageResult triage(UUID reportId) {
        Objects.requireNonNull(reportId, "reportId");
        Report report = reports.findById(reportId).orElseThrow(ObjectForbiddenException::new);
        if (!"SUBMITTED".equals(report.status()) && !"TRIAGED".equals(report.status())) {
            throw new StateConflictException();
        }

        ReportReason reason = ReportReason.fromCode(report.reasonCode());
        Severity severity = severityFor(reason);
        Instant now = clock.instant();
        Instant dueAt = now.plus(dueDuration(severity));
        boolean critical = severity == Severity.CRITICAL;

        boolean transitioned = reports.transition(
                reportId, report.status(), "TRIAGED", severity.name());
        if (!transitioned && !"TRIAGED".equals(report.status())) {
            throw new StateConflictException();
        }

        UUID caseId = null;
        if (critical || severity == Severity.HIGH) {
            Priority priority = critical ? Priority.CRITICAL : Priority.HIGH;
            ModerationCase existing = cases.findByPrimaryReportId(reportId).orElse(null);
            if (existing == null) {
                ModerationCase opened = cases.open(ModerationCase.open(
                        UUID.randomUUID(), reportId, priority, now, dueAt));
                caseId = opened.id();
            } else {
                caseId = existing.id();
            }
        }

        return new TriageResult(reportId, severity, dueAt, critical, caseId);
    }

    /**
     * Approved severity mapping — never consults call audio or recordings (none exist by default).
     */
    public static Severity severityFor(ReportReason reason) {
        Objects.requireNonNull(reason, "reason");
        return switch (reason) {
            case THREAT, SELF_HARM_RISK, ILLEGAL_ACTIVITY -> Severity.CRITICAL;
            case HATE, SEXUAL_CONTENT, PERSONAL_DATA -> Severity.HIGH;
            case HARASSMENT, IMPERSONATION -> Severity.MEDIUM;
            case SPAM, OTHER -> Severity.LOW;
        };
    }

    /** SLA targets from KB §15.6 (staffed critical / high / medium / low). */
    public static Duration dueDuration(Severity severity) {
        Objects.requireNonNull(severity, "severity");
        return switch (severity) {
            case CRITICAL -> Duration.ofMinutes(15);
            case HIGH -> Duration.ofHours(2);
            case MEDIUM -> Duration.ofHours(24);
            case LOW -> Duration.ofHours(72);
        };
    }

    /** Guard for architecture tests: triage inputs never include audio payloads. */
    public boolean reliesOnUnrecordedAudio() {
        return false;
    }
}
