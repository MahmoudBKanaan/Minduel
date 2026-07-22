package com.minduel.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.getByType

class MinduelAndroidHiltConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.google.devtools.ksp")
        pluginManager.apply("com.google.dagger.hilt.android")
        val libraries = extensions.getByType<VersionCatalogsExtension>().named("libs")
        dependencies.add("implementation", libraries.findLibrary("hilt.android").get())
        dependencies.add("ksp", libraries.findLibrary("hilt.compiler").get())
        Unit
    }
}
