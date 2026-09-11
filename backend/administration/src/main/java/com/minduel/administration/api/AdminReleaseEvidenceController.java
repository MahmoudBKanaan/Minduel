package com.minduel.administration.api;

import com.minduel.administration.application.AdminOperationContext;
import com.minduel.administration.application.operations.AdminReleaseEvidenceService;
import com.minduel.administration.security.AdminPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/admin/v1/release-evidence")
public class AdminReleaseEvidenceController {
    private final AdminReleaseEvidenceService evidence;

    public AdminReleaseEvidenceController(AdminReleaseEvidenceService evidence) {
        this.evidence = evidence;
    }

    @GetMapping
    public List<Map<String, Object>> list(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @RequestParam(required = false) String releaseKey,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "100") @Min(1) @Max(200) int limit) {
        return evidence.list(context(principal, purpose, request), releaseKey, status, limit);
    }

    @GetMapping("/{evidenceId}")
    public Map<String, Object> detail(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @PathVariable UUID evidenceId) {
        return evidence.detail(context(principal, purpose, request), evidenceId);
    }

    @PostMapping
    public Map<String, Object> append(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @Valid @RequestBody AppendEvidence body) {
        return evidence.append(
                context(principal, purpose, request),
                body.releaseKey(),
                body.evidenceType(),
                body.title(),
                body.status(),
                body.sourceRef(),
                body.summary(),
                body.changeReason());
    }

    private static AdminOperationContext context(AdminPrincipal principal, String purpose, HttpServletRequest request) {
        return AdminOperationContext.from(principal, purpose, request);
    }

    public record AppendEvidence(
            @NotBlank @Size(max = 80) String releaseKey,
            @NotBlank @Size(max = 60) String evidenceType,
            @NotBlank @Size(max = 200) String title,
            @NotBlank @Size(max = 20) String status,
            @NotBlank @Size(max = 500) String sourceRef,
            @NotBlank @Size(max = 2000) String summary,
            @NotBlank @Size(max = 500) String changeReason) {}
}
