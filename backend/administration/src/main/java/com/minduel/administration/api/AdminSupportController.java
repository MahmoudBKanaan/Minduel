package com.minduel.administration.api;

import com.minduel.administration.application.AdminOperationContext;
import com.minduel.administration.application.support.AdminSupportWorkflowService;
import com.minduel.administration.security.AdminPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/admin/v1/support/accounts")
public class AdminSupportController {
    private final AdminSupportWorkflowService support;

    public AdminSupportController(AdminSupportWorkflowService support) {
        this.support = support;
    }

    @GetMapping("/{accountId}")
    public Map<String, Object> account(
            @AuthenticationPrincipal AdminPrincipal p,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @PathVariable UUID accountId) {
        return support.account(context(p, purpose, request), accountId);
    }

    @GetMapping("/{accountId}/sessions")
    public List<Map<String, Object>> sessions(
            @AuthenticationPrincipal AdminPrincipal p,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @PathVariable UUID accountId) {
        return support.sessions(context(p, purpose, request), accountId);
    }

    @GetMapping("/{accountId}/technical")
    public Map<String, Object> technical(
            @AuthenticationPrincipal AdminPrincipal p,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @PathVariable UUID accountId) {
        return support.technical(context(p, purpose, request), accountId);
    }

    @PostMapping("/{accountId}/revoke-sessions")
    public Map<String, Object> revoke(
            @AuthenticationPrincipal AdminPrincipal p,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @PathVariable UUID accountId,
            @Valid @RequestBody Reason body) {
        return support.revokeSessions(context(p, purpose, request), accountId, body.changeReason());
    }

    private static AdminOperationContext context(AdminPrincipal p, String purpose, HttpServletRequest request) {
        return AdminOperationContext.from(p, purpose, request);
    }

    public record Reason(@NotBlank @Size(max = 500) String changeReason) {}
}
