package com.minduel.administration.api;

import com.minduel.administration.application.AdminOperationContext;
import com.minduel.administration.application.configuration.AdminConfigurationWorkflowService;
import com.minduel.administration.security.AdminPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/admin/v1/configuration")
public class AdminConfigurationController {
    private final AdminConfigurationWorkflowService configuration;

    public AdminConfigurationController(AdminConfigurationWorkflowService configuration) {
        this.configuration = configuration;
    }

    @GetMapping("/runtime")
    public List<Map<String, Object>> runtime(
            @AuthenticationPrincipal AdminPrincipal p,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @RequestParam(defaultValue = "LOCAL") String environment) {
        return configuration.configurations(context(p, purpose, request), environment);
    }

    @PutMapping("/runtime/{key}")
    public Map<String, Object> putRuntime(
            @AuthenticationPrincipal AdminPrincipal p,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @PathVariable String key,
            @Valid @RequestBody RuntimePut body) {
        return configuration.putConfiguration(
                context(p, purpose, request),
                key,
                body.environment(),
                body.expectedVersion(),
                body.schemaVersion(),
                body.value(),
                body.changeReason());
    }

    @GetMapping("/feature-flags")
    public List<Map<String, Object>> flags(
            @AuthenticationPrincipal AdminPrincipal p,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @RequestParam(defaultValue = "LOCAL") String environment) {
        return configuration.featureFlags(context(p, purpose, request), environment);
    }

    @PutMapping("/feature-flags/{key}")
    public Map<String, Object> putFlag(
            @AuthenticationPrincipal AdminPrincipal p,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @PathVariable String key,
            @Valid @RequestBody FlagPut body) {
        return configuration.putFeatureFlag(
                context(p, purpose, request),
                key,
                body.environment(),
                body.expectedVersion(),
                body.enabled(),
                body.value(),
                body.changeReason());
    }

    @GetMapping("/kill-switches")
    public List<Map<String, Object>> switches(
            @AuthenticationPrincipal AdminPrincipal p,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @RequestParam(defaultValue = "LOCAL") String environment) {
        return configuration.killSwitches(context(p, purpose, request), environment);
    }

    @PutMapping("/kill-switches/{switchName}")
    public Map<String, Object> putSwitch(
            @AuthenticationPrincipal AdminPrincipal p,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @PathVariable String switchName,
            @Valid @RequestBody KillSwitchPut body) {
        return configuration.putKillSwitch(
                context(p, purpose, request),
                switchName,
                body.environment(),
                body.expectedVersion(),
                body.active(),
                body.changeReason());
    }

    @GetMapping("/consent-policies")
    public List<Map<String, Object>> consentPolicies(
            @AuthenticationPrincipal AdminPrincipal p,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request) {
        return configuration.consentPolicies(context(p, purpose, request));
    }

    @PutMapping("/consent-policies/{policyType}")
    public Map<String, Object> publishConsentPolicy(
            @AuthenticationPrincipal AdminPrincipal p,
            @RequestHeader("X-Admin-Purpose") String purpose,
            HttpServletRequest request,
            @PathVariable String policyType,
            @Valid @RequestBody ConsentPolicyPut body) {
        return configuration.publishConsentPolicy(
                context(p, purpose, request),
                policyType,
                body.expectedPolicyVersion(),
                body.version(),
                body.englishTitle(),
                body.englishBody(),
                body.arabicTitle(),
                body.arabicBody(),
                body.changeReason());
    }

    private static AdminOperationContext context(AdminPrincipal p, String purpose, HttpServletRequest request) {
        return AdminOperationContext.from(p, purpose, request);
    }

    public record RuntimePut(
            @NotBlank @Size(max = 20) String environment,
            @Min(0) Integer expectedVersion,
            @Min(1) int schemaVersion,
            @NotNull Map<String, Object> value,
            @NotBlank @Size(max = 500) String changeReason) {}

    public record FlagPut(
            @NotBlank @Size(max = 20) String environment,
            @Min(0) Integer expectedVersion,
            boolean enabled,
            @NotNull Map<String, Object> value,
            @NotBlank @Size(max = 500) String changeReason) {}

    public record KillSwitchPut(
            @NotBlank @Size(max = 20) String environment,
            @Min(0) Integer expectedVersion,
            boolean active,
            @NotBlank @Size(max = 500) String changeReason) {}

    public record ConsentPolicyPut(
            @Size(max = 40) String expectedPolicyVersion,
            @NotBlank @Size(max = 40) String version,
            @NotBlank @Size(max = 200) String englishTitle,
            @NotBlank @Size(max = 50000) String englishBody,
            @NotBlank @Size(max = 200) String arabicTitle,
            @NotBlank @Size(max = 50000) String arabicBody,
            @NotBlank @Size(max = 500) String changeReason) {}
}
