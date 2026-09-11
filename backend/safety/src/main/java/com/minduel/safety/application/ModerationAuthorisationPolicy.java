package com.minduel.safety.application;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Static RBAC matrix for moderation and related portal roles (KB §25.1).
 *
 * <p>Support agents have no restricted safety data. Auditors are read-only. Ordinary participants
 * have no portal permissions. Trust and Safety lead includes moderator capabilities plus policy
 * configuration.
 */
@Component
public final class ModerationAuthorisationPolicy {

    public boolean allows(ModerationStaffRole role, ModerationPermission permission) {
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(permission, "permission");
        return permissionsFor(role).contains(permission);
    }

    /** Roles that satisfy {@link ModeratorAuthorityPort#isModerator(java.util.UUID)} semantics. */
    public boolean isModeratorRole(ModerationStaffRole role) {
        return role == ModerationStaffRole.MODERATOR || role == ModerationStaffRole.TRUST_AND_SAFETY_LEAD;
    }

    public Set<ModerationPermission> permissionsFor(ModerationStaffRole role) {
        Objects.requireNonNull(role, "role");
        return switch (role) {
            case MODERATOR ->
                EnumSet.of(
                        ModerationPermission.REVIEW_REPORTS,
                        ModerationPermission.APPLY_ACTIONS,
                        ModerationPermission.DECIDE_APPEALS,
                        ModerationPermission.RESTRICTED_SAFETY_DATA);
            case TRUST_AND_SAFETY_LEAD ->
                EnumSet.of(
                        ModerationPermission.REVIEW_REPORTS,
                        ModerationPermission.APPLY_ACTIONS,
                        ModerationPermission.DECIDE_APPEALS,
                        ModerationPermission.CONFIGURE_POLICY,
                        ModerationPermission.RESTRICTED_SAFETY_DATA,
                        ModerationPermission.READ_AUDIT_EVIDENCE);
            case SUPPORT_AGENT -> EnumSet.noneOf(ModerationPermission.class);
            case PRIVACY_OPERATOR -> EnumSet.of(ModerationPermission.PROCESS_PRIVACY_RIGHTS);
            case SECURITY_AUDITOR -> EnumSet.of(ModerationPermission.READ_AUDIT_EVIDENCE);
            case ORDINARY_PARTICIPANT -> EnumSet.noneOf(ModerationPermission.class);
        };
    }
}
