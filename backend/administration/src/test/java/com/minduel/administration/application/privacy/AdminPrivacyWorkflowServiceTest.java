package com.minduel.administration.application.privacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.administration.application.AdminOperationContext;
import com.minduel.administration.application.PrivilegedAuditService;
import com.minduel.administration.security.AdminAuthorizationService;
import com.minduel.administration.security.AdminPrincipal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

class AdminPrivacyWorkflowServiceTest {
    @Test
    void legalHoldQueueConvertsPostgresArrayScopeToJsonArray() throws Exception {
        var jdbc = mock(NamedParameterJdbcTemplate.class);
        var audit = mock(PrivilegedAuditService.class);
        var scope = mock(java.sql.Array.class);
        when(scope.getArray()).thenReturn(new String[] {"account:00000000-0000-4000-8000-000000000001"});
        when(jdbc.queryForList(anyString(), any(MapSqlParameterSource.class)))
                .thenReturn(List.of(Map.of("id", UUID.randomUUID(), "scope", scope, "status", "ACTIVE")));
        var service = new AdminPrivacyWorkflowService(
                jdbc,
                new AdminAuthorizationService(),
                audit,
                new ObjectMapper().findAndRegisterModules(),
                Clock.fixed(Instant.parse("2026-08-09T00:00:00Z"), ZoneOffset.UTC));
        var principal = new AdminPrincipal(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "issuer",
                "subject",
                "Privacy Operator",
                Set.of("PRIVACY_OPERATOR"),
                Instant.parse("2026-08-09T00:05:00Z"));

        var holds =
                service.holds(new AdminOperationContext(principal, "legal hold queue", UUID.randomUUID()), null, 100);

        assertEquals(
                List.of("account:00000000-0000-4000-8000-000000000001"),
                holds.getFirst().get("scope"));
    }
}
