package com.minduel.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.JavaVersion
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

class MinduelAndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.application")
        pluginManager.apply("minduel.android.compose")
        pluginManager.apply("minduel.android.hilt")
        pluginManager.apply("minduel.android.test")
        pluginManager.apply("minduel.quality")

        val injectedSigningValues = SigningCredentialsResolver.requiredKeys.associateWith { key ->
            providers.gradleProperty(key)
                .orElse(providers.environmentVariable(key))
                .orNull
        }
        val signingSecretFile = providers.gradleProperty(SigningCredentialsResolver.secretFileKey)
            .orElse(providers.environmentVariable(SigningCredentialsResolver.secretFileKey))
            .orNull
            ?.let { path -> rootProject.file(path) }
        val signingResolution = SigningCredentialsResolver.resolve(
            injectedValues = injectedSigningValues,
            secretFile = signingSecretFile,
        )
        val signingCredentials = signingResolution.credentials

        extensions.configure<ApplicationExtension> {
            namespace = "com.minduel.app"
            compileSdk = 37
            defaultConfig {
                applicationId = "com.minduel"
                minSdk = 28
                targetSdk = 36
                versionCode = 1
                versionName = "0.1.0"
                testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
            }
            buildFeatures { buildConfig = false }
            val releaseSigning = signingCredentials?.let { credentials ->
                signingConfigs.create("releaseInjected") {
                    storeFile = rootProject.file(credentials.storeFilePath)
                    storePassword = credentials.storePassword
                    keyAlias = credentials.keyAlias
                    keyPassword = credentials.keyPassword
                }
            }
            buildTypes {
                getByName("debug") {
                    enableUnitTestCoverage = true
                }
                getByName("release") {
                    isMinifyEnabled = true
                    isShrinkResources = true
                    proguardFiles(
                        getDefaultProguardFile("proguard-android-optimize.txt"),
                        "proguard-rules.pro",
                    )
                    signingConfig = releaseSigning
                }
            }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_25
                targetCompatibility = JavaVersion.VERSION_25
            }
            packaging {
                resources.excludes += setOf("META-INF/AL2.0", "META-INF/LGPL2.1")
            }
            lint {
                abortOnError = true
                warningsAsErrors = true
                // Ticket 2318 / KB §34 — no user-facing hard-coded strings
                enable += setOf("HardcodedText")
                error += setOf("HardcodedText")
                disable += setOf(
                    "AndroidGradlePluginVersion",
                    "GradleDependency",
                    "NewerVersionAvailable",
                )
                checkReleaseBuilds = true
                checkDependencies = true
                htmlReport = true
                xmlReport = true
                sarifReport = true
            }
        }
        tasks.configureEach {
            if (name.contains("release", ignoreCase = true)) {
                doFirst {
                    val credentials = signingResolution.credentials
                    if (credentials == null) {
                        throw GradleException(signingResolution.safeFailureMessage())
                    }
                    val storeFile = rootProject.file(credentials.storeFilePath)
                    if (!storeFile.isFile) {
                        throw GradleException(
                            "Release signing keystore is absent or is not a file; " +
                                "inject a valid ${SigningCredentialsResolver.storeFileKey}",
                        )
                    }
                }
            }
        }
        extensions.configure<KotlinAndroidProjectExtension> {
            if (isCoreModule()) explicitApi()
        }
        configureProductionKotlinCompilation()
    }
}
