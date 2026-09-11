package com.minduel.administration.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.administration.security.AdminPrincipal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

class PrivilegedAuditServiceTest {
    @Test
    void writesActorPurposeObjectBeforeAfterReasonOutcomeCorrelationAndTimestamp() {
        var jdbc = mock(NamedParameterJdbcTemplate.class);
        Instant now = Instant.parse("2026-08-09T00:00:00Z");
        UUID actorId = UUID.randomUUID();
        UUID objectId = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();
        AdminPrincipal actor = new AdminPrincipal(
                actorId, UUID.randomUUID(), "issuer", "subject", "Reviewer", Set.of("CONTENT_REVIEWER"), now);
        var service = new PrivilegedAuditService(
                jdbc, new ObjectMapper().findAndRegisterModules(), Clock.fixed(now, ZoneOffset.UTC));

        service.write(
                new AdminOperationContext(actor, "review approved content", correlationId),
                "CONTENT_APPROVE",
                "QUESTION_VERSION",
                objectId,
                Map.of("lifecycle", "IN_REVIEW"),
                Map.of("lifecycle", "APPROVED"),
                "independent review passed");

        ArgumentCaptor<MapSqlParameterSource> parameters = ArgumentCaptor.forClass(MapSqlParameterSource.class);
        verify(jdbc).queryForObject(anyString(), parameters.capture(), eq(Boolean.class));
        assertEquals(actorId, parameters.getValue().getValue("actorId"));
        assertEquals(objectId, parameters.getValue().getValue("objectId"));
        assertEquals(correlationId, parameters.getValue().getValue("correlationId"));
        assertEquals(Timestamp.from(now), parameters.getValue().getValue("occurredAt"));
        String metadata = (String) parameters.getValue().getValue("metadata");
        assertTrue(metadata.contains("WRITE"));
        assertTrue(metadata.contains("before"));
        assertTrue(metadata.contains("after"));
        assertTrue(metadata.contains("independent review passed"));
    }
}
