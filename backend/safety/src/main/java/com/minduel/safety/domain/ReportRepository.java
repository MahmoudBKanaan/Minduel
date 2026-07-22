package com.minduel.safety.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReportRepository {
    Report submit(Report report);

    Optional<Report> findById(UUID id);

    List<Report> findTargetReports(UUID targetAccountId);

    List<Report> findModerationQueue(String status, String severity);

    boolean transition(UUID reportId, String expectedStatus, String nextStatus, String severity);
}
