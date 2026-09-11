package com.minduel.buildlogic

import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

class MinduelAndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.library")
        pluginManager.apply("minduel.android.test")
        pluginManager.apply("minduel.quality")
        extensions.configure<LibraryExtension> {
            namespace = "com.minduel" + target.path.replace(':', '.').replace('-', '.')
            compileSdk = 37
            defaultConfig {
                minSdk = 28
                testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
                consumerProguardFiles("consumer-rules.pro")
            }
            buildFeatures { buildConfig = false }
            buildTypes {
                getByName("debug") {
                    enableUnitTestCoverage = true
                }
                create("benchmark") {
                    initWith(getByName("release"))
                    matchingFallbacks += listOf("release")
                }
            }
            lint {
                abortOnError = true
                warningsAsErrors = true
                // Ticket 2318 / KB §34 — no user-facing hard-coded strings
                enable += setOf("HardcodedText")
                error += setOf("HardcodedText")
                checkReleaseBuilds = true
                checkDependencies = true
                htmlReport = true
                xmlReport = true
                sarifReport = true
            }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_25
                targetCompatibility = JavaVersion.VERSION_25
            }
        }
        extensions.configure<KotlinAndroidProjectExtension> {
            if (isCoreModule()) explicitApi()
        }
        configureProductionKotlinCompilation()
    }
}
