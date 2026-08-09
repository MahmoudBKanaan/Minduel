package com.minduel.administration.api;

import com.minduel.administration.application.AdminOperationContext;
import com.minduel.administration.application.moderation.AdminModerationWorkflowService;
import com.minduel.administration.application.moderation.AdminModerationWorkflowService.ActionInput;
import com.minduel.administration.application.moderation.AdminModerationWorkflowService.EvidenceInput;
import com.minduel.administration.application.moderation.AdminModerationWorkflowService.FindingInput;
import com.minduel.administration.security.AdminPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/admin/v1/moderation")
public class AdminModerationController {
    private final AdminModerationWorkflowService moderation;

    public AdminModerationController(AdminModerationWorkflowService moderation) {
        this.moderation = moderation;
    }

    @GetMapping("/reports")
    public List<Map<String, Object>> reports(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String severity,
            @RequestParam(defaultValue = "100") @Min(1) @Max(200) int limit) {
        return moderation.reportQueue(context(principal, purpose, servletRequest), status, severity, limit);
    }

    @PostMapping("/reports/{reportId}/cases")
    public Map<String, Object> openCase(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID reportId,
            @Valid @RequestBody OpenCaseRequest request) {
        return moderation.openCase(
                context(principal, purpose, servletRequest), reportId, request.priority(), request.changeReason());
    }

    @GetMapping("/cases/{caseId}")
    public Map<String, Object> caseDetail(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID caseId) {
        return moderation.caseDetail(context(principal, purpose, servletRequest), caseId);
    }

    @PatchMapping("/cases/{caseId}")
    public Map<String, Object> transitionCase(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID caseId,
            @Valid @RequestBody CaseTransitionRequest request) {
        return moderation.transitionCase(
                context(principal, purpose, servletRequest),
                caseId,
                request.expectedVersion(),
                request.state(),
                request.priority(),
                request.assignedTo(),
                request.dueAt(),
                request.changeReason());
    }

    @PostMapping("/cases/{caseId}/evidence")
    public Map<String, Object> evidence(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID caseId,
            @Valid @RequestBody EvidenceRequest request) {
        return moderation.addEvidence(
                context(principal, purpose, servletRequest),
                caseId,
                request.expectedVersion(),
                new EvidenceInput(
                        request.evidenceType(),
                        request.sourceObjectType(),
                        request.sourceObjectId(),
                        request.metadata(),
                        request.changeReason()));
    }

    @PostMapping("/cases/{caseId}/findings")
    public Map<String, Object> finding(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID caseId,
            @Valid @RequestBody FindingRequest request) {
        return moderation.addFinding(
                context(principal, purpose, servletRequest),
                caseId,
                request.expectedVersion(),
                new FindingInput(
                        request.findingCode(), request.determination(), request.summary(), request.changeReason()));
    }

    @PostMapping("/cases/{caseId}/actions")
    public Map<String, Object> action(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID caseId,
            @Valid @RequestBody ActionRequest request) {
        return moderation.addAction(
                context(principal, purpose, servletRequest),
                caseId,
                request.expectedVersion(),
                new ActionInput(
                        request.actionType(),
                        request.reasonCode(),
                        request.startsAt(),
                        request.endsAt(),
                        request.changeReason()));
    }

    @PostMapping("/cases/{caseId}/sanctions")
    public Map<String, Object> sanction(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID caseId,
            @Valid @RequestBody ActionRequest request) {
        return action(principal, purpose, servletRequest, caseId, request);
    }

    @PostMapping("/cases/{caseId}/links")
    public Map<String, Object> link(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID caseId,
            @Valid @RequestBody LinkCaseRequest request) {
        return moderation.linkCase(
                context(principal, purpose, servletRequest),
                caseId,
                request.expectedVersion(),
                request.linkedCaseId(),
                request.relation(),
                request.changeReason());
    }

    @GetMapping("/appeals")
    public List<Map<String, Object>> appeals(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @RequestParam(required = false) String state,
            @RequestParam(defaultValue = "100") @Min(1) @Max(200) int limit) {
        return moderation.appealQueue(context(principal, purpose, servletRequest), state, limit);
    }

    @PostMapping("/appeals/{appealId}/decision")
    public Map<String, Object> decideAppeal(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID appealId,
            @Valid @RequestBody AppealDecisionRequest request) {
        return moderation.decideAppeal(
                context(principal, purpose, servletRequest),
                appealId,
                request.expectedVersion(),
                request.decision(),
                request.changeReason());
    }

    private static AdminOperationContext context(AdminPrincipal principal, String purpose, HttpServletRequest request) {
        return AdminOperationContext.from(principal, purpose, request);
    }

    public record OpenCaseRequest(
            @NotBlank @Size(max = 20) String priority,
            @NotBlank @Size(max = 500) String changeReason) {}

    public record CaseTransitionRequest(
            @Min(0) long expectedVersion,
            @NotBlank @Size(max = 30) String state,
            @NotBlank @Size(max = 20) String priority,
            UUID assignedTo,
            Instant dueAt,
            @NotBlank @Size(max = 500) String changeReason) {}

    public record EvidenceRequest(
            @Min(0) long expectedVersion,
            @NotBlank @Size(max = 40) String evidenceType,
            @NotBlank @Size(max = 40) String sourceObjectType,
            UUID sourceObjectId,
            @Size(max = 30) Map<@Size(max = 80) String, Object> metadata,
            @NotBlank @Size(max = 500) String changeReason) {}

    public record FindingRequest(
            @Min(0) long expectedVersion,
            @NotBlank @Size(max = 60) String findingCode,
            @NotBlank @Size(max = 20) String determination,
            @NotBlank @Size(max = 1000) String summary,
            @NotBlank @Size(max = 500) String changeReason) {}

    public record ActionRequest(
            @Min(0) long expectedVersion,
            @NotBlank @Size(max = 30) String actionType,
            @NotBlank @Size(max = 60) String reasonCode,
            Instant startsAt,
            Instant endsAt,
            @NotBlank @Size(max = 500) String changeReason) {}

    public record LinkCaseRequest(
            @Min(0) long expectedVersion,
            UUID linkedCaseId,
            @NotBlank @Size(max = 40) String relation,
            @NotBlank @Size(max = 500) String changeReason) {}

    public record AppealDecisionRequest(
            @Min(0) long expectedVersion,
            @NotBlank @Size(max = 20) String decision,
            @NotBlank @Size(max = 1000) String changeReason) {}
}
