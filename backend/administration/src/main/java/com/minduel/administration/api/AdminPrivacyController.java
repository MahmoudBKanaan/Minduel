package com.minduel.administration.api;

import com.minduel.administration.application.AdminOperationContext;
import com.minduel.administration.application.privacy.AdminPrivacyWorkflowService;
import com.minduel.administration.security.AdminPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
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
@RequestMapping("/admin/v1/privacy")
public class AdminPrivacyController {
    private final AdminPrivacyWorkflowService privacy;

    public AdminPrivacyController(AdminPrivacyWorkflowService privacy) {
        this.privacy = privacy;
    }

    @GetMapping("/requests")
    public List<Map<String, Object>> queue(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String verificationStatus,
            @RequestParam(defaultValue = "100") @Min(1) @Max(200) int limit) {
        return privacy.queue(context(principal, purpose, servletRequest), type, status, verificationStatus, limit);
    }

    @GetMapping("/requests/{requestId}")
    public Map<String, Object> detail(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID requestId) {
        return privacy.detail(context(principal, purpose, servletRequest), requestId);
    }

    @PatchMapping("/requests/{requestId}/verification")
    public Map<String, Object> verification(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID requestId,
            @Valid @RequestBody VerificationRequest request) {
        return privacy.setVerification(
                context(principal, purpose, servletRequest),
                requestId,
                request.expectedVersion(),
                request.status(),
                request.method(),
                request.changeReason());
    }

    @PostMapping("/requests/{requestId}/processing")
    public Map<String, Object> processing(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID requestId,
            @Valid @RequestBody VersionedReason request) {
        return privacy.startProcessing(
                context(principal, purpose, servletRequest),
                requestId,
                request.expectedVersion(),
                request.changeReason());
    }

    @PostMapping("/requests/{requestId}/processor-steps")
    public Map<String, Object> createStep(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID requestId,
            @Valid @RequestBody CreateProcessorStep request) {
        return privacy.createProcessorStep(
                context(principal, purpose, servletRequest),
                requestId,
                request.expectedVersion(),
                request.processorKey(),
                request.operation(),
                request.changeReason());
    }

    @PatchMapping("/requests/{requestId}/processor-steps/{stepId}")
    public Map<String, Object> updateStep(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID requestId,
            @PathVariable UUID stepId,
            @Valid @RequestBody UpdateProcessorStep request) {
        return privacy.updateProcessorStep(
                context(principal, purpose, servletRequest),
                requestId,
                stepId,
                request.expectedVersion(),
                request.status(),
                request.evidenceRef(),
                request.changeReason());
    }

    @PostMapping("/requests/{requestId}/exceptions")
    public Map<String, Object> createException(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID requestId,
            @Valid @RequestBody CreateException request) {
        return privacy.addException(
                context(principal, purpose, servletRequest),
                requestId,
                request.expectedVersion(),
                request.type(),
                request.reason(),
                request.changeReason());
    }

    @PostMapping("/requests/{requestId}/exceptions/{exceptionId}/resolve")
    public Map<String, Object> resolveException(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID requestId,
            @PathVariable UUID exceptionId,
            @Valid @RequestBody ResolveException request) {
        return privacy.resolveException(
                context(principal, purpose, servletRequest),
                requestId,
                exceptionId,
                request.expectedVersion(),
                request.resolution(),
                request.changeReason());
    }

    @PostMapping("/requests/{requestId}/complete")
    public Map<String, Object> complete(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID requestId,
            @Valid @RequestBody CompleteRequest request) {
        return privacy.complete(
                context(principal, purpose, servletRequest),
                requestId,
                request.expectedVersion(),
                request.exportObjectKey(),
                request.expiresAt(),
                request.retainedScope(),
                request.changeReason());
    }

    @GetMapping("/holds")
    public List<Map<String, Object>> holds(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "100") @Min(1) @Max(200) int limit) {
        return privacy.holds(context(principal, purpose, servletRequest), status, limit);
    }

    @PostMapping("/holds")
    public Map<String, Object> createHold(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @Valid @RequestBody CreateHold request) {
        return privacy.createHold(
                context(principal, purpose, servletRequest),
                request.scope(),
                request.authorityRef(),
                request.startsAt(),
                request.expiresAt(),
                request.nextReviewAt(),
                request.changeReason());
    }

    @PostMapping("/holds/{holdId}/review")
    public Map<String, Object> reviewHold(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID holdId,
            @Valid @RequestBody ReviewHold request) {
        return privacy.reviewHold(
                context(principal, purpose, servletRequest),
                holdId,
                request.expectedVersion(),
                request.nextReviewAt(),
                request.changeReason());
    }

    @PostMapping("/holds/{holdId}/release")
    public Map<String, Object> releaseHold(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID holdId,
            @Valid @RequestBody Reason request) {
        return privacy.releaseHold(
                context(principal, purpose, servletRequest), holdId, request.expectedVersion(), request.changeReason());
    }

    private static AdminOperationContext context(AdminPrincipal p, String purpose, HttpServletRequest request) {
        return AdminOperationContext.from(p, purpose, request);
    }

    public record VerificationRequest(
            @Min(0) long expectedVersion,
            @NotBlank @Size(max = 20) String status,
            @Size(max = 40) String method,
            @NotBlank @Size(max = 500) String changeReason) {}

    public record VersionedReason(
            @Min(0) long expectedVersion,
            @NotBlank @Size(max = 500) String changeReason) {}

    public record CreateProcessorStep(
            @Min(0) long expectedVersion,
            @NotBlank @Size(max = 80) String processorKey,
            @NotBlank @Size(max = 30) String operation,
            @NotBlank @Size(max = 500) String changeReason) {}

    public record UpdateProcessorStep(
            @Min(0) long expectedVersion,
            @NotBlank @Size(max = 30) String status,
            @Size(max = 255) String evidenceRef,
            @NotBlank @Size(max = 500) String changeReason) {}

    public record CreateException(
            @Min(0) long expectedVersion,
            @NotBlank @Size(max = 40) String type,
            @NotBlank @Size(max = 1000) String reason,
            @NotBlank @Size(max = 500) String changeReason) {}

    public record ResolveException(
            @Min(0) long expectedVersion,
            @NotBlank @Size(max = 1000) String resolution,
            @NotBlank @Size(max = 500) String changeReason) {}

    public record CompleteRequest(
            @Min(0) long expectedVersion,
            @Size(max = 255) String exportObjectKey,
            Instant expiresAt,
            @Size(max = 100) List<@NotBlank @Size(max = 100) String> retainedScope,
            @NotBlank @Size(max = 500) String changeReason) {}

    public record CreateHold(
            @NotEmpty @Size(max = 100) List<@NotBlank @Size(max = 120) String> scope,
            @NotBlank @Size(max = 255) String authorityRef,
            Instant startsAt,
            @NotNull Instant expiresAt,
            @NotNull Instant nextReviewAt,
            @NotBlank @Size(max = 255) String changeReason) {}

    public record ReviewHold(
            @Min(0) long expectedVersion,
            @NotNull Instant nextReviewAt,
            @NotBlank @Size(max = 255) String changeReason) {}

    public record Reason(
            @Min(0) long expectedVersion,
            @NotBlank @Size(max = 255) String changeReason) {}
}
