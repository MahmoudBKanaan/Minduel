package com.minduel.feature.auth
import org.junit.Assert.assertNotEquals
import org.junit.Test

class IdentityBoundaryTest {
    @Test fun invariantHolds() {
        assertNotEquals(PublicIdentity("Alias", "avatar-1").alias, PrivateAccountReference("private-1").value)
    }
}
