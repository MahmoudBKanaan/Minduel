package com.minduel.administration.api;

import com.minduel.administration.application.AdminOperationContext;
import com.minduel.administration.application.audit.AdminAuditWorkflowService;
import com.minduel.administration.application.audit.AdminAuditWorkflowService.AuditQuery;
import com.minduel.administration.application.audit.AdminAuditWorkflowService.ExportArtifact;
import com.minduel.administration.security.AdminPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/admin/v1/audit/events")
public class AdminAuditController {
    private final AdminAuditWorkflowService audit;

    public AdminAuditController(AdminAuditWorkflowService audit) {
        this.audit = audit;
    }

    @GetMapping
    public List<Map<String, Object>> search(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @RequestParam Instant from,
            @RequestParam Instant to,
            @RequestParam(required = false) String actorType,
            @RequestParam(required = false) UUID actorId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String objectType,
            @RequestParam(required = false) UUID objectId,
            @RequestParam(required = false) String outcome,
            @RequestParam(required = false) UUID correlationId,
            @RequestParam(defaultValue = "100") @Min(1) @Max(500) int limit) {
        return audit.search(
                context(principal, purpose, request),
                query(from, to, actorType, actorId, action, objectType, objectId, outcome, correlationId),
                limit);
    }

    @GetMapping(value = "/export", produces = "text/csv")
    public ResponseEntity<byte[]> export(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @RequestParam Instant from,
            @RequestParam Instant to,
            @RequestParam(required = false) String actorType,
            @RequestParam(required = false) UUID actorId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String objectType,
            @RequestParam(required = false) UUID objectId,
            @RequestParam(required = false) String outcome,
            @RequestParam(required = false) UUID correlationId) {
        ExportArtifact artifact = audit.export(
                context(principal, purpose, request),
                query(from, to, actorType, actorId, action, objectType, objectId, outcome, correlationId));
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(artifact.filename())
                                .build()
                                .toString())
                .header("X-Export-Row-Count", Integer.toString(artifact.rowCount()))
                .body(artifact.body());
    }

    @GetMapping("/{eventId}")
    public Map<String, Object> detail(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @PathVariable UUID eventId) {
        return audit.detail(context(principal, purpose, request), eventId);
    }

    private static AuditQuery query(
            Instant from,
            Instant to,
            String actorType,
            UUID actorId,
            String action,
            String objectType,
            UUID objectId,
            String outcome,
            UUID correlationId) {
        return new AuditQuery(from, to, actorType, actorId, action, objectType, objectId, outcome, correlationId);
    }

    private static AdminOperationContext context(AdminPrincipal principal, String purpose, HttpServletRequest request) {
        return AdminOperationContext.from(principal, purpose, request);
    }
}
