package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ApiBoundaryMdcFilterTest {
    @Test
    void distinguishesAdministratorParticipantAndInternalRoutes() {
        assertEquals("admin", ApiBoundaryMdcFilter.boundary("/admin/v1/audit/events"));
        assertEquals("participant", ApiBoundaryMdcFilter.boundary("/v1/profile"));
        assertEquals("participant", ApiBoundaryMdcFilter.boundary("/ws/events"));
        assertEquals("internal", ApiBoundaryMdcFilter.boundary("/actuator/health"));
    }
}
