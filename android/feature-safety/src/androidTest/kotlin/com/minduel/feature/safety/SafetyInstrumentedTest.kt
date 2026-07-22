package com.minduel.feature.safety

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SafetyInstrumentedTest {
    @Test
    fun featurePackageIsStable() {
        assertEquals("com.minduel.feature.safety", javaClass.packageName)
    }
}
