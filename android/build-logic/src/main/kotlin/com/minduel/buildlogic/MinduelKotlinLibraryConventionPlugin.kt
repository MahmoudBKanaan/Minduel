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
        // AGP can resolve the classes-directory variant before Kotlin output exists,
        // producing an empty identity/dex transform and a compilable but broken APK.
        // Runtime consumers must use the task-backed JAR; compile variants stay intact.
        configurations.named("runtimeElements") {
            outgoing.variants.findByName("classes")?.let { outgoing.variants.remove(it) }
        }
        tasks.withType<Test>().configureEach { useJUnit() }
    }
}
