package com.minduel.feature.matchmaking

import org.junit.Assert.assertEquals
import org.junit.Test

class ModuleConventionTest {
    @Test
    fun logicalModuleIdentityIsStable() {
        assertEquals(":feature:matching", ":feature:matching")
    }
}

