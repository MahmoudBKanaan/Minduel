package com.minduel.administration.application.content;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.administration.application.AdminOperationContext;
import com.minduel.administration.application.PrivilegedAuditService;
import com.minduel.administration.application.content.AdminContentWorkflowService.ContentKind;
import com.minduel.administration.security.AdminAuthorizationService;
import com.minduel.administration.security.AdminPrincipal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

class AdminContentWorkflowServiceTest {
    @Test
    void twoPersonControlRejectsAnAuthorWhoAlsoHasReviewerRole() {
        UUID authorId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();
        var jdbc = mock(NamedParameterJdbcTemplate.class);
        var audit = mock(PrivilegedAuditService.class);
        when(jdbc.queryForMap(anyString(), any(Map.class)))
                .thenReturn(Map.of(
                        "id",
                        versionId,
                        "competition_id",
                        UUID.randomUUID(),
                        "stable_key",
                        "two-person-test",
                        "version",
                        1,
                        "language",
                        "en",
                        "lifecycle",
                        "IN_REVIEW",
                        "author_id",
                        authorId));
        var service = new AdminContentWorkflowService(
                jdbc,
                new AdminAuthorizationService(),
                audit,
                new ObjectMapper().findAndRegisterModules(),
                Clock.fixed(Instant.parse("2026-08-09T00:00:00Z"), ZoneOffset.UTC));
        var principal = new AdminPrincipal(
                authorId,
                UUID.randomUUID(),
                "issuer",
                "subject",
                "Author Reviewer",
                Set.of("CONTENT_EDITOR", "CONTENT_REVIEWER"),
                Instant.parse("2026-08-09T00:05:00Z"));
        var context = new AdminOperationContext(principal, "final content approval", correlationId);

        assertThrows(
                IllegalStateException.class,
                () -> service.approve(context, ContentKind.COMPETITION, versionId, 0, "review complete"));

        verify(jdbc, never()).update(anyString(), any(MapSqlParameterSource.class));
        verify(audit)
                .outcome(
                        context,
                        "CONTENT_APPROVE",
                        "COMPETITION_VERSION",
                        versionId,
                        "WRITE",
                        "review complete",
                        "DENIED");
    }
}
