package com.minduel.administration.api;

import com.minduel.administration.application.AdminOperationContext;
import com.minduel.administration.application.operations.AdminAccessReviewService;
import com.minduel.administration.security.AdminPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/admin/v1/access-reviews")
public class AdminAccessReviewController {
    private final AdminAccessReviewService accessReviews;

    public AdminAccessReviewController(AdminAccessReviewService accessReviews) {
        this.accessReviews = accessReviews;
    }

    @GetMapping
    public List<Map<String, Object>> list(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @RequestParam(defaultValue = "100") @Min(1) @Max(200) int limit) {
        return accessReviews.list(AdminOperationContext.from(principal, purpose, request), limit);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, Object> record(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @RequestBody Map<String, Object> command) {
        return accessReviews.record(AdminOperationContext.from(principal, purpose, request), command);
    }
}
