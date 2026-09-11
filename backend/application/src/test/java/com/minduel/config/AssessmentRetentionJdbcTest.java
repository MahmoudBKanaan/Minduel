package com.minduel.config;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.minduel.assessment.application.port.RawResponseRetentionPort.RawResponsePurgeJob;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class AssessmentRetentionJdbcTest {
    @Test
    void bindsPostgresCompatibleTimestampsForPendingAndCompletedJobs() {
        Instant created = Instant.parse("2026-09-11T12:00:00Z");
        Instant purge = created.plus(90, ChronoUnit.DAYS);
        for (Instant completed : new Instant[] {null, purge.plusSeconds(1)}) {
            JdbcTemplate jdbc = mock(JdbcTemplate.class);
            var job = new RawResponsePurgeJob(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                    created, purge, completed);
            new ParticipantDomainRuntimeConfig.JdbcRawResponseRetentionPort(jdbc).schedulePurge(job);
            verify(jdbc).update(anyString(), eq(job.vectorId()), eq(job.accountId()), eq(job.assessmentVersionId()),
                    eq(Timestamp.from(created)), eq(Timestamp.from(purge)),
                    eq(completed == null ? null : Timestamp.from(completed)));
        }
    }
}
