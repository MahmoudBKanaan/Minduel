package com.minduel.buildlogic

import org.junit.Assert.assertEquals
import org.junit.Test

class ConventionPluginRegistrationTest {
    @Test
    fun applicationConventionHasStableImplementationClass() {
        assertEquals(
            "com.minduel.buildlogic.MinduelAndroidApplicationConventionPlugin",
            MinduelAndroidApplicationConventionPlugin::class.qualifiedName,
        )
    }

    @Test
    fun requiredAtomicConventionsHaveStableImplementationClasses() {
        assertEquals(
            listOf(
                "MinduelAndroidApplicationConventionPlugin",
                "MinduelAndroidLibraryConventionPlugin",
                "MinduelAndroidComposeConventionPlugin",
                "MinduelAndroidHiltConventionPlugin",
                "MinduelAndroidRoomConventionPlugin",
                "MinduelAndroidTestConventionPlugin",
                "MinduelKotlinLibraryConventionPlugin",
            ),
            listOf(
                MinduelAndroidApplicationConventionPlugin::class.simpleName,
                MinduelAndroidLibraryConventionPlugin::class.simpleName,
                MinduelAndroidComposeConventionPlugin::class.simpleName,
                MinduelAndroidHiltConventionPlugin::class.simpleName,
                MinduelAndroidRoomConventionPlugin::class.simpleName,
                MinduelAndroidTestConventionPlugin::class.simpleName,
                MinduelKotlinLibraryConventionPlugin::class.simpleName,
            ),
        )
    }
}
