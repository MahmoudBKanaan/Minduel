package com.minduel.app

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ApplicationPackageTest {
    @Test
    fun runtimeUsesMinduelApplicationFromProductionPackage() {
        val application = ApplicationProvider.getApplicationContext<MinduelApplication>()

        assertTrue(application is MinduelApplication)
        assertEquals("com.minduel.app", application.javaClass.packageName)
        assertEquals("com.minduel", application.packageName)
    }
}
