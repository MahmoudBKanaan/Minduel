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
    fun cameraTilesAreActionsAndNeverCuratedIdentityChoices() {
        assertEquals(2, MinduelCuratedAvatars.count { it.isPhotoPicker })
        assertEquals(16, MinduelCuratedAvatars.count { !it.isPhotoPicker })
        assertTrue(MinduelCuratedAvatars.filter { it.isPhotoPicker }.all { it.catalogueNumber in setOf(9, 18) })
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
