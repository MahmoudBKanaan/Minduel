package com.minduel.feature.history

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HistoryInstrumentedTest {
    @Test
    fun featurePackageIsStable() {
        assertEquals("com.minduel.feature.history", javaClass.packageName)
    }
}
