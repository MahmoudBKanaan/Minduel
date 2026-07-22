package com.minduel.buildlogic

import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

class MinduelKotlinLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("org.jetbrains.kotlin.jvm")
        pluginManager.apply("minduel.quality")
        extensions.configure<JavaPluginExtension> {
            sourceCompatibility = JavaVersion.VERSION_25
            targetCompatibility = JavaVersion.VERSION_25
            withSourcesJar()
        }
        extensions.configure<KotlinJvmProjectExtension> { jvmToolchain(25) }
        extensions.configure<KotlinJvmProjectExtension> {
            if (isCoreModule()) explicitApi()
        }
        configureProductionKotlinCompilation()
        tasks.withType<Test>().configureEach { useJUnit() }
    }
}
