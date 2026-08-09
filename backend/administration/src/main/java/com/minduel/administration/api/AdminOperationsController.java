package com.minduel.administration.api;

import com.minduel.administration.application.AdminOperationContext;
import com.minduel.administration.application.operations.AdminOperationsWorkflowService;
import com.minduel.administration.security.AdminPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/v1/operations")
public class AdminOperationsController {
    private final AdminOperationsWorkflowService operations;

    public AdminOperationsController(AdminOperationsWorkflowService operations) {
        this.operations = operations;
    }

    @GetMapping("/status")
    public Map<String, Object> status(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request) {
        return operations.status(context(principal, purpose, request));
    }

    @GetMapping("/health")
    public Map<String, Object> health(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request) {
        return operations.health(context(principal, purpose, request));
    }

    @GetMapping("/queues")
    public Map<String, Object> queues(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request) {
        return operations.queues(context(principal, purpose, request));
    }

    @GetMapping("/media")
    public Map<String, Object> media(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request) {
        return operations.media(context(principal, purpose, request));
    }

    @GetMapping("/retention-jobs")
    public Map<String, Object> retention(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request) {
        return operations.retention(context(principal, purpose, request));
    }

    private static AdminOperationContext context(AdminPrincipal principal, String purpose, HttpServletRequest request) {
        return AdminOperationContext.from(principal, purpose, request);
    }
}
