package com.minduel.administration.security;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/** Central fail-closed role-to-permission policy; controllers never supply permissions or roles. */
public final class AdminAuthorizationService {
    private static final Map<AdminRole, Set<AdminPermission>> GRANTS = grants();

    public void require(AdminPrincipal principal, AdminPermission permission) {
        if (principal == null
                || principal.roles().stream()
                        .map(AdminAuthorizationService::safeRole)
                        .flatMap(java.util.Optional::stream)
                        .noneMatch(role -> GRANTS.getOrDefault(role, Set.of()).contains(permission))) {
            throw new AdminAuthorizationException("administrator lacks permission " + permission);
        }
    }

    public Set<AdminPermission> permissions(AdminPrincipal principal) {
        return permissionsForRoles(principal.roles());
    }

    public Set<AdminPermission> permissionsForRoles(Set<String> roles) {
        EnumSet<AdminPermission> permissions = EnumSet.noneOf(AdminPermission.class);
        roles.stream()
                .map(AdminAuthorizationService::safeRole)
                .flatMap(java.util.Optional::stream)
                .forEach(role -> permissions.addAll(GRANTS.getOrDefault(role, Set.of())));
        return Set.copyOf(permissions);
    }

    private static java.util.Optional<AdminRole> safeRole(String value) {
        try {
            return java.util.Optional.of(AdminRole.parse(value));
        } catch (RuntimeException ignored) {
            return java.util.Optional.empty();
        }
    }

    private static Map<AdminRole, Set<AdminPermission>> grants() {
        EnumMap<AdminRole, Set<AdminPermission>> grants = new EnumMap<>(AdminRole.class);
        grants.put(AdminRole.CONTENT_EDITOR, EnumSet.of(AdminPermission.CONTENT_READ, AdminPermission.CONTENT_AUTHOR));
        grants.put(
                AdminRole.CONTENT_REVIEWER,
                EnumSet.of(
                        AdminPermission.CONTENT_READ,
                        AdminPermission.CONTENT_APPROVE,
                        AdminPermission.CONTENT_PUBLISH));
        grants.put(
                AdminRole.MODERATOR,
                EnumSet.of(AdminPermission.MODERATION_READ, AdminPermission.MODERATION_INVESTIGATE));
        grants.put(
                AdminRole.TRUST_SAFETY_LEAD,
                EnumSet.of(
                        AdminPermission.MODERATION_READ,
                        AdminPermission.MODERATION_INVESTIGATE,
                        AdminPermission.MODERATION_SANCTION,
                        AdminPermission.APPEAL_DECIDE));
        grants.put(AdminRole.PRIVACY_OPERATOR, EnumSet.of(AdminPermission.PRIVACY_READ, AdminPermission.PRIVACY_WRITE));
        grants.put(AdminRole.SUPPORT_AGENT, EnumSet.of(AdminPermission.SUPPORT_READ, AdminPermission.SUPPORT_WRITE));
        grants.put(
                AdminRole.SYSTEM_ADMINISTRATOR,
                EnumSet.of(
                        AdminPermission.SUPPORT_READ,
                        AdminPermission.SUPPORT_WRITE,
                        AdminPermission.CONFIGURATION_READ,
                        AdminPermission.CONFIGURATION_WRITE,
                        AdminPermission.OPERATIONS_READ,
                        AdminPermission.OPERATIONS_WRITE,
                        AdminPermission.AUDIT_READ,
                        AdminPermission.RELEASE_EVIDENCE_READ));
        grants.put(
                AdminRole.SECURITY_AUDITOR,
                EnumSet.of(
                        AdminPermission.CONFIGURATION_READ,
                        AdminPermission.OPERATIONS_READ,
                        AdminPermission.AUDIT_READ,
                        AdminPermission.RELEASE_EVIDENCE_READ,
                        AdminPermission.ACCESS_REVIEW_WRITE,
                        AdminPermission.RELEASE_EVIDENCE_WRITE));
        return Map.copyOf(grants);
    }
}
