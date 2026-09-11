package com.minduel.baselineprofile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Structural unit tests for baseline profile generator (ticket 2251). */
class BaselineProfileContractTest {

    @Test
    fun routesCoverRequiredJourneySurface() {
        val routes = BaselineProfileGenerator.ROUTES
        assertTrue(routes.contains("startup"))
        assertTrue(routes.contains("home"))
        assertTrue(routes.contains("assessment"))
        assertTrue(routes.contains("competition_discovery"))
        assertTrue(routes.contains("battle"))
        assertEquals(5, routes.size)
    }

    @Test
    fun targetPackageIsProduction() {
        assertEquals("com.minduel.app", BaselineProfileGenerator.TARGET_PACKAGE)
    }
}
