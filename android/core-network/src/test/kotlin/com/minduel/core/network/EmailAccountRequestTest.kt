package com.minduel.core.network

import org.junit.Assert.assertEquals
import org.junit.Test

class EmailAccountRequestTest {
    private val populatedForm = EmailAccountRequest(
        "person@example.test", "synthetic password", "device", "Test phone", "challenge", "012345",
        "Test Person", "OTHER", "AGE_18_29",
    )

    @Test fun loginOmitsAllRegistrationFieldsWhenSwitchingTabs() {
        assertEquals(setOf("email", "password", "deviceId", "deviceName"), populatedForm.fields("password/login").map { it.first }.toSet())
    }

    @Test fun recoverySendsCodeButNotDemographicsOrName() {
        assertEquals(setOf("email", "password", "deviceId", "deviceName", "challengeId", "code"),
            populatedForm.fields("password/reset").map { it.first }.toSet())
    }

    @Test fun registrationIncludesAllDesignFields() {
        assertEquals(setOf("email", "password", "deviceId", "deviceName", "challengeId", "code", "name", "sex", "ageBand"),
            populatedForm.fields("register").map { it.first }.toSet())
    }
}
