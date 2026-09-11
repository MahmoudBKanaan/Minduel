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

    @Test
    fun aliasFeedbackDistinguishesFormatFromServerAvailability() {
        assertEquals(R.string.profile_alias_help, profileAliasFeedbackResource(false, ProfileAliasAvailability.NOT_CHECKED))
        assertEquals(R.string.profile_alias_checking, profileAliasFeedbackResource(true, ProfileAliasAvailability.CHECKING))
        assertEquals(R.string.profile_alias_available, profileAliasFeedbackResource(true, ProfileAliasAvailability.AVAILABLE))
        assertEquals(R.string.profile_alias_unavailable, profileAliasFeedbackResource(true, ProfileAliasAvailability.UNAVAILABLE))
        assertEquals(R.string.profile_alias_check_failed, profileAliasFeedbackResource(true, ProfileAliasAvailability.CHECK_FAILED))
    }
}
