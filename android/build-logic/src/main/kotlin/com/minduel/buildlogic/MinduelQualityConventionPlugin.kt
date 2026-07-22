package com.minduel.buildlogic

import io.gitlab.arturbosch.detekt.extensions.DetektExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jlleitschuh.gradle.ktlint.KtlintExtension

class MinduelQualityConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("io.gitlab.arturbosch.detekt")
        pluginManager.apply("org.jlleitschuh.gradle.ktlint")

        extensions.configure<DetektExtension> {
            buildUponDefaultConfig = true
            allRules = false
            parallel = true
            ignoreFailures = false
            basePath = rootDir.absolutePath
            config.setFrom(rootProject.file("config/detekt/detekt.yml"))
        }
        extensions.configure<KtlintExtension> {
            android.set(true)
            ignoreFailures.set(false)
            outputToConsole.set(true)
        }
    }
}
