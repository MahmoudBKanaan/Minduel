package com.minduel.feature.settings

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsInstrumentedTest {
    @Test
    fun featurePackageIsStable() {
        assertEquals("com.minduel.feature.settings", javaClass.packageName)
    }
}
