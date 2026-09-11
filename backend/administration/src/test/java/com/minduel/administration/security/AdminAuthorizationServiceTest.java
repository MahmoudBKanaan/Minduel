package com.minduel.administration.security;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AdminAuthorizationServiceTest {
    private final AdminAuthorizationService authorization = new AdminAuthorizationService();

    @Test
    void enforcesTheEightAuthoritativeRolesWithoutImplicitCrossRoleGrants() {
        assertGrant("CONTENT_EDITOR", AdminPermission.CONTENT_AUTHOR);
        assertGrant("CONTENT_REVIEWER", AdminPermission.CONTENT_APPROVE);
        assertGrant("MODERATOR", AdminPermission.MODERATION_INVESTIGATE);
        assertGrant("TRUST_SAFETY_LEAD", AdminPermission.MODERATION_SANCTION);
        assertGrant("PRIVACY_OPERATOR", AdminPermission.PRIVACY_WRITE);
        assertGrant("SUPPORT_AGENT", AdminPermission.SUPPORT_WRITE);
        assertGrant("SYSTEM_ADMINISTRATOR", AdminPermission.CONFIGURATION_WRITE);
        assertGrant("SECURITY_AUDITOR", AdminPermission.AUDIT_READ);

        assertThrows(
                AdminAuthorizationException.class,
                () -> authorization.require(principal("CONTENT_EDITOR"), AdminPermission.CONTENT_APPROVE));
        assertThrows(
                AdminAuthorizationException.class,
                () -> authorization.require(principal("MODERATOR"), AdminPermission.MODERATION_SANCTION));
        assertThrows(
                AdminAuthorizationException.class,
                () -> authorization.require(principal("UNKNOWN_ROLE"), AdminPermission.OPERATIONS_READ));
    }

    @Test
    void projectsPermissionsFromServerRolesForTheAdministratorSpa() {
        Set<AdminPermission> permissions =
                authorization.permissionsForRoles(Set.of("SYSTEM_ADMINISTRATOR", "UNKNOWN_ROLE"));
        assertTrue(permissions.contains(AdminPermission.OPERATIONS_READ));
        assertTrue(permissions.contains(AdminPermission.CONFIGURATION_WRITE));
        assertFalse(permissions.contains(AdminPermission.CONTENT_APPROVE));
    }

    private void assertGrant(String role, AdminPermission permission) {
        assertDoesNotThrow(() -> authorization.require(principal(role), permission));
    }

    private static AdminPrincipal principal(String role) {
        return new AdminPrincipal(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "issuer",
                "subject",
                "Admin",
                Set.of(role),
                Instant.parse("2026-08-09T00:05:00Z"));
    }
}
