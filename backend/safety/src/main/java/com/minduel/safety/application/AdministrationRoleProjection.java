package com.minduel.safety.application;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Least-field administration projection for each privileged operational role. */
public final class AdministrationRoleProjection {
    private static final Map<ModerationStaffRole, Set<String>> ALLOWED_FIELDS = Map.of(
            ModerationStaffRole.MODERATOR,
            Set.of(
                    "caseId",
                    "reportId",
                    "reasonCode",
                    "severity",
                    "reporterAlias",
                    "targetAlias",
                    "battleId",
                    "battleState",
                    "priorActionCount"),
            ModerationStaffRole.TRUST_AND_SAFETY_LEAD,
            Set.of(
                    "caseId",
                    "reportId",
                    "reasonCode",
                    "severity",
                    "targetAlias",
                    "battleId",
                    "priorReportCount",
                    "priorSanctionCount",
                    "appealStatus",
                    "escalationStatus"),
            ModerationStaffRole.SUPPORT_AGENT,
            Set.of(
                    "supportCaseId",
                    "accountStatus",
                    "publicAlias",
                    "appVersion",
                    "platform",
                    "errorCode",
                    "correlationId"),
            ModerationStaffRole.PRIVACY_OPERATOR,
            Set.of(
                    "privacyRequestId",
                    "requestType",
                    "requestStatus",
                    "requestedAt",
                    "deadlineAt",
                    "processorStatuses",
                    "legalHoldStatus"),
            ModerationStaffRole.SECURITY_AUDITOR,
            Set.of(
                    "auditEventId",
                    "occurredAt",
                    "eventType",
                    "actorRole",
                    "outcome",
                    "correlationId",
                    "riskCode",
                    "sourceNetworkClass"));

    private static final Set<String> ALWAYS_FORBIDDEN = Set.of(
            "email",
            "phone",
            "rawaudio",
            "transcript",
            "recordingurl",
            "affinityvector",
            "refreshtoken",
            "accesstoken",
            "privatekey",
            "reportnote",
            "exactip",
            "devicefingerprint");

    public Map<String, Object> project(ModerationStaffRole role, Map<String, ?> source) {
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(source, "source");
        Set<String> allowed = ALLOWED_FIELDS.get(role);
        if (allowed == null || role == ModerationStaffRole.ORDINARY_PARTICIPANT) {
            throw new SecurityException("role has no administration projection");
        }
        LinkedHashMap<String, Object> result = new LinkedHashMap<>();
        for (String field : allowed) {
            if (source.containsKey(field)) {
                result.put(field, source.get(field));
            }
        }
        assertLeastField(role, result);
        return Map.copyOf(result);
    }

    public static Set<String> allowedFields(ModerationStaffRole role) {
        Set<String> fields = ALLOWED_FIELDS.get(role);
        return fields == null ? Set.of() : fields;
    }

    public static void assertLeastField(ModerationStaffRole role, Map<String, ?> projection) {
        Set<String> allowed = ALLOWED_FIELDS.getOrDefault(role, Set.of());
        for (String field : projection.keySet()) {
            String normalised = field.toLowerCase(Locale.ROOT);
            if (!allowed.contains(field) || ALWAYS_FORBIDDEN.contains(normalised)) {
                throw new SecurityException("excessive administration field for " + role + ": " + field);
            }
        }
    }
}
