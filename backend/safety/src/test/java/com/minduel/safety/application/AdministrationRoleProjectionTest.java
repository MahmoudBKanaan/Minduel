package com.minduel.safety.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class AdministrationRoleProjectionTest {
    private final AdministrationRoleProjection projection = new AdministrationRoleProjection();

    @ParameterizedTest
    @EnumSource(
            value = ModerationStaffRole.class,
            names = {"MODERATOR", "TRUST_AND_SAFETY_LEAD", "SUPPORT_AGENT", "PRIVACY_OPERATOR", "SECURITY_AUDITOR"})
    void representativeProjectionContainsOnlyTheRoleAllowList(ModerationStaffRole role) {
        Map<String, Object> representative = new HashMap<>();
        for (ModerationStaffRole candidate : ModerationStaffRole.values()) {
            for (String field : AdministrationRoleProjection.allowedFields(candidate)) {
                representative.put(field, "representative");
            }
        }
        representative.put("email", "private@example.invalid");
        representative.put("affinityVector", "[redacted]");
        representative.put("rawAudio", "forbidden");
        Map<String, Object> result = projection.project(role, representative);
        assertEquals(AdministrationRoleProjection.allowedFields(role), result.keySet());
        assertTrue(Set.copyOf(AdministrationRoleProjection.allowedFields(role)).containsAll(result.keySet()));
        assertFalse(result.containsKey("email"));
        assertFalse(result.containsKey("affinityVector"));
        assertFalse(result.containsKey("rawAudio"));
    }

    @Test
    void failsOnAnyExcessiveFieldAndDeniesOrdinaryParticipant() {
        assertThrows(
                SecurityException.class,
                () -> AdministrationRoleProjection.assertLeastField(
                        ModerationStaffRole.SUPPORT_AGENT, Map.of("reportId", "excessive")));
        assertThrows(
                SecurityException.class, () -> projection.project(ModerationStaffRole.ORDINARY_PARTICIPANT, Map.of()));
    }
}
