package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class AdminSecurityBoundaryTest {
    @Test
    void highRiskPathsRequireStepUpButLoginDoesNot() {
        assertTrue(requires("DELETE", "/admin/v1/sessions/00000000-0000-4000-8000-000000000001"));
        assertTrue(requires("POST", "/admin/v1/moderation/cases/case-1/actions"));
        assertTrue(requires("POST", "/admin/v1/moderation/cases/case-1/sanctions"));
        assertTrue(requires("POST", "/admin/v1/moderation/appeals/appeal-1/decision"));
        assertTrue(requires("POST", "/admin/v1/content/QUESTION/version-1/approve"));
        assertTrue(requires("POST", "/admin/v1/content/COMPETITION/version-1/activate"));
        assertTrue(requires("PATCH", "/admin/v1/configuration"));
        assertFalse(requires("POST", "/admin/v1/auth/local"));
        assertFalse(requires("GET", "/admin/v1/audit/events"));
    }

    @Test
    void adminChainDoesNotUseParticipantAuthenticationFilter() throws Exception {
        String source = Files.readString(Path.of("src/main/java/com/minduel/config/SecurityConfig.java"));
        int adminStart = source.indexOf("SecurityFilterChain adminSecurity");
        int participantStart = source.indexOf("SecurityFilterChain participantSecurity");
        String admin = source.substring(adminStart, participantStart);
        assertTrue(admin.contains("AdminSessionAuthenticationFilter"));
        assertFalse(admin.contains("AccessTokenAuthenticationFilter"));
    }

    private static boolean requires(String method, String uri) {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getMethod()).thenReturn(method);
        when(request.getRequestURI()).thenReturn(uri);
        return AdminStepUpFilter.requiresStepUp(request);
    }
}
