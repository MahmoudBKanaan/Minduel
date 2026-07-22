package com.minduel.feature.privacy

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PrivacyInstrumentedTest {
    @Test
    fun featurePackageIsStable() {
        assertEquals("com.minduel.feature.privacy", javaClass.packageName)
    }
}
