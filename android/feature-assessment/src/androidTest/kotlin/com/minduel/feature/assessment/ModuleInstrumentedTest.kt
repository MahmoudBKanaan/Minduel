package com.minduel.feature.assessment
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ModuleInstrumentedTest {
    @Test fun packageIsStable() {
        assertTrue(javaClass.packageName.startsWith("com.minduel.feature"))
    }
}
