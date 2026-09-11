package com.minduel.administration.api;

import com.minduel.administration.security.AdminAuthorizationService;
import com.minduel.administration.security.AdminPermission;
import com.minduel.administration.security.AdminPrincipal;
import com.minduel.administration.security.AdminSessionService;
import com.minduel.administration.security.AdminSessionView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/v1")
public class AdminAuthenticationController {
    private final AdminSessionService sessions;
    private final AdminAuthorizationService authorization;

    public AdminAuthenticationController(AdminSessionService sessions, AdminAuthorizationService authorization) {
        this.sessions = sessions;
        this.authorization = authorization;
    }

    @PostMapping("/auth/local")
    public IssuedSessionResponse login(@Valid @RequestBody AssertionRequest request) {
        var issued = sessions.login(request.issuer(), request.subject(), request.assertion());
        return new IssuedSessionResponse(
                issued.token(),
                issued.session(),
                permissionNames(issued.session().roles()));
    }

    @PostMapping("/auth/step-up")
    public SessionContextResponse stepUp(
            @AuthenticationPrincipal AdminPrincipal principal, @Valid @RequestBody AssertionRequest request) {
        return context(sessions.stepUp(principal, request.issuer(), request.subject(), request.assertion()));
    }

    @GetMapping("/auth/me")
    public SessionContextResponse current(@AuthenticationPrincipal AdminPrincipal principal) {
        return context(sessions.current(principal));
    }

    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal AdminPrincipal principal) {
        sessions.logout(principal);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/sessions")
    public List<AdminSessionView> list(@AuthenticationPrincipal AdminPrincipal principal) {
        return sessions.list(principal);
    }

    @DeleteMapping("/sessions/{sessionId}")
    public ResponseEntity<Void> revoke(
            @AuthenticationPrincipal AdminPrincipal principal, @PathVariable UUID sessionId) {
        sessions.revoke(principal, sessionId);
        return ResponseEntity.noContent().build();
    }

    public record AssertionRequest(
            @NotBlank @Size(max = 255) String issuer,
            @NotBlank @Size(max = 255) String subject,
            @NotBlank @Size(min = 32, max = 2048) String assertion) {}

    private SessionContextResponse context(AdminSessionView session) {
        return new SessionContextResponse(session, permissionNames(session.roles()));
    }

    private Set<String> permissionNames(Set<String> roles) {
        return authorization.permissionsForRoles(roles).stream()
                .map(AdminPermission::name)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    public record SessionContextResponse(AdminSessionView session, Set<String> permissions) {}

    public record IssuedSessionResponse(String token, AdminSessionView session, Set<String> permissions) {}
}
