package com.minduel.safety.infrastructure.persistence;

import com.minduel.safety.domain.Report;
import com.minduel.safety.domain.ReportRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ReportRepositoryAdapter implements ReportRepository {
    private final SpringDataReportRepository reports;
    private final EntityManager entityManager;

    ReportRepositoryAdapter(SpringDataReportRepository reports, EntityManager entityManager) {
        this.reports = reports;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public Report submit(Report report) {
        ReportEntity entity = new ReportEntity(
                report.id(),
                report.reporterAccountId(),
                report.targetAccountId(),
                report.battleId(),
                report.reasonCode(),
                report.noteCiphertext(),
                report.severity(),
                report.status(),
                report.createdAt());
        try {
            entityManager.persist(entity);
            entityManager.flush();
        } catch (org.hibernate.exception.ConstraintViolationException ex) {
            throw new DataIntegrityViolationException("report already exists", ex);
        }
        return toDomain(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Report> findById(UUID id) {
        return reports.findById(id).map(ReportRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Report> findTargetReports(UUID targetAccountId) {
        return reports.findByTargetAccountIdOrderByCreatedAtDesc(targetAccountId).stream()
                .map(ReportRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Report> findModerationQueue(String status, String severity) {
        return reports.findByStatusAndSeverityOrderByCreatedAtAsc(status, severity).stream()
                .map(ReportRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean transition(UUID reportId, String expectedStatus, String nextStatus, String severity) {
        return reports.transitionIfCurrent(reportId, expectedStatus, nextStatus, severity) == 1;
    }

    private static Report toDomain(ReportEntity entity) {
        return new Report(
                entity.getId(),
                entity.getReporterAccountId(),
                entity.getTargetAccountId(),
                entity.getBattleId(),
                entity.getReasonCode(),
                entity.getNoteCiphertext(),
                entity.getSeverity(),
                entity.getStatus(),
                entity.getCreatedAt());
    }
}
