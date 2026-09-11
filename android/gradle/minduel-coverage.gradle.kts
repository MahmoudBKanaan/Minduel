/**
 * Android unit-test coverage gates (ticket 2173 / KB §31.2).
 *
 * ViewModel, use-case and repository types: 85% line / 80% branch.
 * Threshold SSOT: minduel/config/coverage/android-coverage.yaml
 *
 * Apply per Android module: `apply(from = rootProject.file("gradle/minduel-coverage.gradle.kts"))`
 */

import org.gradle.api.tasks.testing.Test
import org.gradle.testing.jacoco.plugins.JacocoPlugin
import org.gradle.testing.jacoco.plugins.JacocoPluginExtension
import org.gradle.testing.jacoco.plugins.JacocoTaskExtension
import org.gradle.testing.jacoco.tasks.JacocoCoverageVerification
import org.gradle.testing.jacoco.tasks.JacocoReport

val minduelLineMinimum = "0.85".toBigDecimal()
val minduelBranchMinimum = "0.80".toBigDecimal()

pluginManager.apply(JacocoPlugin::class.java)

extensions.configure<JacocoPluginExtension>("jacoco") {
    toolVersion = "0.8.13"
}

tasks.withType<Test>().configureEach {
    extensions.findByType(JacocoTaskExtension::class.java)?.isEnabled = true
}

fun filteredClassDirs(): org.gradle.api.file.FileCollection {
    val javaTree = fileTree(layout.buildDirectory.dir("intermediates/javac")) {
        include("**/*ViewModel*.class", "**/*UseCase*.class", "**/*Repository*.class")
        exclude(
            "**/R.class",
            "**/R$*.class",
            "**/BuildConfig.*",
            "**/*_Factory*",
            "**/*_HiltModules*",
            "**/di/**",
        )
    }
    val kotlinTree = fileTree(layout.buildDirectory.dir("tmp/kotlin-classes")) {
        include("**/*ViewModel*.class", "**/*UseCase*.class", "**/*Repository*.class")
        exclude(
            "**/R.class",
            "**/R$*.class",
            "**/BuildConfig.*",
            "**/*_Factory*",
            "**/*_HiltModules*",
            "**/di/**",
        )
    }
    return files(javaTree, kotlinTree)
}

tasks.register<JacocoReport>("jacocoViewModelUseCaseRepositoryReport") {
    group = "verification"
    description = "JaCoCo report filtered to ViewModels, use cases and repositories (KB §31.2)."
    dependsOn(tasks.withType<Test>())
    reports {
        xml.required.set(true)
        html.required.set(true)
        csv.required.set(false)
    }
    classDirectories.setFrom(filteredClassDirs())
    sourceDirectories.setFrom(files("src/main/java", "src/main/kotlin"))
    executionData.setFrom(
        fileTree(layout.buildDirectory) {
            include("**/*.exec", "**/*.ec")
        },
    )
}

tasks.register<JacocoCoverageVerification>("jacocoViewModelUseCaseRepositoryVerification") {
    group = "verification"
    description =
        "Enforces 85% line / 80% branch on ViewModel, use-case and repository classes (ticket 2173)."
    dependsOn("jacocoViewModelUseCaseRepositoryReport")
    violationRules {
        rule {
            element = "BUNDLE"
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = minduelLineMinimum
            }
            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = minduelBranchMinimum
            }
        }
    }
    classDirectories.setFrom(filteredClassDirs())
    sourceDirectories.setFrom(files("src/main/java", "src/main/kotlin"))
    executionData.setFrom(
        fileTree(layout.buildDirectory) {
            include("**/*.exec", "**/*.ec")
        },
    )
}

// Expose thresholds for structural / documentation checks.
extensions.extraProperties["minduelCoverageLineMinimum"] = "0.85"
extensions.extraProperties["minduelCoverageBranchMinimum"] = "0.80"
