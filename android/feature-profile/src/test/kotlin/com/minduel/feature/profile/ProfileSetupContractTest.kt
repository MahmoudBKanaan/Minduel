package com.minduel.feature.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class ProfileSetupContractTest {
    @Test
    fun curatedCatalogueHasTwoUniqueNineItemPages() {
        assertEquals(18, MinduelCuratedAvatars.size)
        assertEquals(18, MinduelCuratedAvatars.map { it.id }.toSet().size)
        MinduelCuratedAvatars.forEach { UUID.fromString(it.id) }
    }

    @Test
    fun aliasPolicyMatchesTheProfileApiBoundary() {
        assertTrue(isProfileAliasValid("Minduel_8"))
        assertTrue(isProfileAliasValid("مناظر-هادئ"))
        assertFalse(isProfileAliasValid("ab"))
        assertFalse(isProfileAliasValid("name@example.com"))
        assertFalse(isProfileAliasValid("two words"))
    }
}
