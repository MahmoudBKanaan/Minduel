package com.minduel.buildlogic
import org.gradle.api.Plugin
import org.gradle.api.Project
class MinduelAndroidLibraryComposeConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("minduel.android.library")
        pluginManager.apply("minduel.android.compose")
    }
}
