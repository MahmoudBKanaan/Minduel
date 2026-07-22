package com.minduel.buildlogic

import org.gradle.api.Project
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

internal fun Project.configureProductionKotlinCompilation() {
    tasks.withType<KotlinCompile>().configureEach {
        compilerOptions.jvmTarget.set(JvmTarget.JVM_25)
        if (!name.contains("test", ignoreCase = true)) {
            compilerOptions.allWarningsAsErrors.set(true)
        }
    }
}

internal fun Project.isCoreModule(): Boolean = path == ":core-common" || path.startsWith(":core:")
