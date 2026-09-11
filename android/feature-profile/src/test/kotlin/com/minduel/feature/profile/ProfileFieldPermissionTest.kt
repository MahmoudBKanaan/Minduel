package com.minduel.feature.profile
import org.junit.Assert.assertFalse
import org.junit.Test

class ProfileFieldPermissionTest {
    @Test fun invariantHolds() {
        val p = ProtectedAttributePolicy.matchingPermission()
        assertFalse(p.visible)
        assertFalse(p.permittedForMatching)
    }
}
