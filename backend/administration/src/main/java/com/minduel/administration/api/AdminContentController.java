package com.minduel.administration.api;

import com.minduel.administration.application.AdminOperationContext;
import com.minduel.administration.application.content.AdminContentWorkflowService;
import com.minduel.administration.application.content.AdminContentWorkflowService.CompetitionDraft;
import com.minduel.administration.application.content.AdminContentWorkflowService.CompetitionLocalization;
import com.minduel.administration.application.content.AdminContentWorkflowService.ContentKind;
import com.minduel.administration.application.content.AdminContentWorkflowService.QuestionDraft;
import com.minduel.administration.application.content.AdminContentWorkflowService.QuestionLocalization;
import com.minduel.administration.security.AdminPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/admin/v1/content")
public class AdminContentController {
    private final AdminContentWorkflowService content;

    public AdminContentController(AdminContentWorkflowService content) {
        this.content = content;
    }

    @GetMapping("/competitions")
    public List<Map<String, Object>> competitions(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @RequestParam(required = false) String lifecycle,
            @RequestParam(defaultValue = "100") @Min(1) @Max(200) int limit) {
        return content.list(context(principal, purpose, request), ContentKind.COMPETITION, lifecycle, limit);
    }

    @GetMapping("/questions")
    public List<Map<String, Object>> questions(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @RequestParam(required = false) String lifecycle,
            @RequestParam(defaultValue = "100") @Min(1) @Max(200) int limit) {
        return content.list(context(principal, purpose, request), ContentKind.QUESTION, lifecycle, limit);
    }

    @GetMapping("/assessment-packs")
    public List<Map<String, Object>> assessmentPacks(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @RequestParam(defaultValue = "100") @Min(1) @Max(200) int limit) {
        return content.assessmentPacks(context(principal, purpose, request), limit);
    }

    @GetMapping("/review")
    public List<Map<String, Object>> reviewQueue(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @RequestParam(defaultValue = "100") @Min(1) @Max(200) int limit) {
        return content.reviewQueue(context(principal, purpose, request), limit);
    }

    @PostMapping("/competitions/drafts")
    public Map<String, Object> createCompetition(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") @NotBlank @Size(max = 100) String purpose,
            HttpServletRequest servletRequest,
            @Valid @RequestBody CompetitionDraftRequest request) {
        return content.createCompetitionDraft(
                context(principal, purpose, servletRequest),
                new CompetitionDraft(
                        request.stableKey(),
                        request.language(),
                        request.difficulty(),
                        request.durationMinutes(),
                        request.safetyClass(),
                        request.localization().toDomain(),
                        request.vector(),
                        request.algorithmVersion()));
    }

    @PostMapping("/questions/drafts")
    public Map<String, Object> createQuestion(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") @NotBlank @Size(max = 100) String purpose,
            HttpServletRequest servletRequest,
            @Valid @RequestBody QuestionDraftRequest request) {
        return content.createQuestionDraft(
                context(principal, purpose, servletRequest),
                new QuestionDraft(
                        request.stableKey(),
                        request.language(),
                        request.difficulty(),
                        request.safetyClass(),
                        request.scoringGuidance(),
                        request.sourceRef(),
                        request.licenceRef(),
                        request.localization().toDomain(),
                        request.affinityTarget(),
                        request.neutralTarget(),
                        request.algorithmVersion()));
    }

    @PutMapping("/competitions/{versionId}/localization")
    public Map<String, Object> competitionLocalization(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID versionId,
            @Valid @RequestBody CompetitionLocalizationUpdate request) {
        return content.updateCompetitionLocalization(
                context(principal, purpose, servletRequest),
                versionId,
                request.expectedVersion(),
                request.localization().toDomain(),
                request.changeReason());
    }

    @PutMapping("/competitions/{versionId}/vector")
    public Map<String, Object> competitionVector(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID versionId,
            @Valid @RequestBody VectorUpdate request) {
        return content.updateCompetitionVector(
                context(principal, purpose, servletRequest),
                versionId,
                request.expectedVersion(),
                request.values(),
                request.algorithmVersion(),
                request.changeReason());
    }

    @PutMapping("/questions/{versionId}/localization")
    public Map<String, Object> questionLocalization(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID versionId,
            @Valid @RequestBody QuestionLocalizationUpdate request) {
        return content.updateQuestionLocalization(
                context(principal, purpose, servletRequest),
                versionId,
                request.expectedVersion(),
                request.localization().toDomain(),
                request.changeReason());
    }

    @PutMapping("/questions/{versionId}/target")
    public Map<String, Object> questionTarget(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID versionId,
            @Valid @RequestBody TargetUpdate request) {
        return content.updateQuestionTarget(
                context(principal, purpose, servletRequest),
                versionId,
                request.expectedVersion(),
                request.values(),
                request.neutral(),
                request.algorithmVersion(),
                request.changeReason());
    }

    @PutMapping("/questions/{versionId}/source-license")
    public Map<String, Object> questionSource(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable UUID versionId,
            @Valid @RequestBody SourceLicenseUpdate request) {
        return content.updateQuestionSource(
                context(principal, purpose, servletRequest),
                versionId,
                request.expectedVersion(),
                request.sourceRef(),
                request.licenceRef(),
                request.changeReason());
    }

    @PostMapping("/{kind}/{versionId}/review")
    public Map<String, Object> review(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable ContentKind kind,
            @PathVariable UUID versionId,
            @Valid @RequestBody ChangeRequest request) {
        return content.submitForReview(
                context(principal, purpose, servletRequest),
                kind,
                versionId,
                request.expectedVersion(),
                request.changeReason());
    }

    @PostMapping("/{kind}/{versionId}/approve")
    public Map<String, Object> approve(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable ContentKind kind,
            @PathVariable UUID versionId,
            @Valid @RequestBody ChangeRequest request) {
        return content.approve(
                context(principal, purpose, servletRequest),
                kind,
                versionId,
                request.expectedVersion(),
                request.changeReason());
    }

    @PostMapping("/{kind}/{versionId}/activate")
    public Map<String, Object> activate(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable ContentKind kind,
            @PathVariable UUID versionId,
            @Valid @RequestBody ChangeRequest request) {
        return content.activate(
                context(principal, purpose, servletRequest),
                kind,
                versionId,
                request.expectedVersion(),
                request.changeReason());
    }

    @PostMapping("/{kind}/{versionId}/suspend")
    public Map<String, Object> suspend(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable ContentKind kind,
            @PathVariable UUID versionId,
            @Valid @RequestBody ChangeRequest request) {
        return content.suspend(
                context(principal, purpose, servletRequest),
                kind,
                versionId,
                request.expectedVersion(),
                request.changeReason());
    }

    @PostMapping("/{kind}/{versionId}/retire")
    public Map<String, Object> retire(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable ContentKind kind,
            @PathVariable UUID versionId,
            @Valid @RequestBody ChangeRequest request) {
        return content.retire(
                context(principal, purpose, servletRequest),
                kind,
                versionId,
                request.expectedVersion(),
                request.changeReason());
    }

    @GetMapping("/{kind}/{versionId}")
    public Map<String, Object> get(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable ContentKind kind,
            @PathVariable UUID versionId) {
        return content.get(context(principal, purpose, servletRequest), kind, versionId);
    }

    @GetMapping("/{kind}/diff")
    public Map<String, Object> diff(
            @AuthenticationPrincipal AdminPrincipal principal,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest servletRequest,
            @PathVariable ContentKind kind,
            @RequestParam UUID fromVersionId,
            @RequestParam UUID toVersionId) {
        return content.diff(context(principal, purpose, servletRequest), kind, fromVersionId, toVersionId);
    }

    private static AdminOperationContext context(AdminPrincipal principal, String purpose, HttpServletRequest request) {
        return AdminOperationContext.from(principal, purpose, request);
    }

    public record CompetitionLocalizationRequest(
            @NotBlank @Size(max = 200) String title,
            @NotBlank @Size(max = 5000) String description,
            @Size(max = 10) List<@Size(max = 500) String> examples,
            @Size(max = 20) List<@Size(max = 500) String> warnings) {
        CompetitionLocalization toDomain() {
            return new CompetitionLocalization(title, description, examples, warnings);
        }
    }

    public record QuestionLocalizationRequest(
            @NotBlank @Size(max = 5000) String wording,
            @Size(max = 5000) String explanation,
            @Size(max = 30) List<@Size(max = 100) String> tags) {
        QuestionLocalization toDomain() {
            return new QuestionLocalization(wording, explanation, tags);
        }
    }

    public record CompetitionDraftRequest(
            @NotBlank @Size(max = 100) String stableKey,
            @NotBlank @Size(min = 2, max = 2) String language,
            @NotBlank @Size(max = 20) String difficulty,
            @Min(1) @Max(1440) int durationMinutes,
            @NotBlank @Size(max = 30) String safetyClass,
            @Valid @NotNull CompetitionLocalizationRequest localization,
            @NotEmpty @Size(min = 32, max = 32) List<@NotNull Double> vector,
            @NotBlank @Size(max = 40) String algorithmVersion) {}

    public record QuestionDraftRequest(
            @NotBlank @Size(max = 100) String stableKey,
            @NotBlank @Size(min = 2, max = 2) String language,
            @NotBlank @Size(max = 20) String difficulty,
            @NotBlank @Size(max = 30) String safetyClass,
            @NotBlank @Size(max = 5000) String scoringGuidance,
            @NotBlank @Size(max = 255) String sourceRef,
            @NotBlank @Size(max = 255) String licenceRef,
            @Valid @NotNull QuestionLocalizationRequest localization,
            @Size(max = 32) List<@NotNull Double> affinityTarget,
            boolean neutralTarget,
            @NotBlank @Size(max = 40) String algorithmVersion) {}

    public record CompetitionLocalizationUpdate(
            @Min(0) long expectedVersion,
            @Valid @NotNull CompetitionLocalizationRequest localization,
            @NotBlank @Size(max = 500) String changeReason) {}

    public record QuestionLocalizationUpdate(
            @Min(0) long expectedVersion,
            @Valid @NotNull QuestionLocalizationRequest localization,
            @NotBlank @Size(max = 500) String changeReason) {}

    public record VectorUpdate(
            @Min(0) long expectedVersion,
            @NotEmpty @Size(min = 32, max = 32) List<@NotNull Double> values,
            @NotBlank @Size(max = 40) String algorithmVersion,
            @NotBlank @Size(max = 500) String changeReason) {}

    public record TargetUpdate(
            @Min(0) long expectedVersion,
            @Size(max = 32) List<@NotNull Double> values,
            boolean neutral,
            @NotBlank @Size(max = 40) String algorithmVersion,
            @NotBlank @Size(max = 500) String changeReason) {}

    public record SourceLicenseUpdate(
            @Min(0) long expectedVersion,
            @NotBlank @Size(max = 255) String sourceRef,
            @NotBlank @Size(max = 255) String licenceRef,
            @NotBlank @Size(max = 500) String changeReason) {}

    public record ChangeRequest(
            @Min(0) long expectedVersion,
            @NotBlank @Size(max = 500) String changeReason) {}
}
