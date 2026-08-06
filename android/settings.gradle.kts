import org.gradle.api.initialization.resolve.RepositoriesMode

pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        exclusiveContent {
            forRepository {
                maven("https://jitpack.io")
            }
            filter {
                includeGroup("com.github.davidliu")
            }
        }
    }
}

rootProject.name = "minduel-android"

val verificationMetadata = file("gradle/verification-metadata.xml")
check(verificationMetadata.isFile) {
    "Strict dependency verification metadata is required at gradle/verification-metadata.xml"
}

include(
    ":app",
    ":core-common",
    ":core-testing",
    ":core:model",
    ":core:network",
    ":core:realtime",
    ":core:media",
    ":core:database",
    ":core:datastore",
    ":core:security",
    ":core:designsystem",
    ":feature:auth",
    ":feature:assessment",
    ":feature:discovery",
    ":feature:matching",
    ":feature:battle",
    ":feature:history",
    ":feature:safety",
    ":feature:privacy",
    ":feature:session",
    ":feature:settings",
    ":feature:profile",
    ":feature-startup",
    ":feature-language",
    ":feature-onboarding",
    ":feature-consent",
    // Performance (ticket 2250) — sources live under tests/performance/android
    ":macrobenchmark",
)

// Ticket 2250: macrobenchmark module path
project(":macrobenchmark").projectDir =
    file("../tests/performance/android/macrobenchmark")
project(":core:model").projectDir = file("core-model")
project(":core:designsystem").projectDir = file("core-designsystem")
project(":core:network").projectDir = file("core-network")
project(":core:realtime").projectDir = file("core-realtime")
project(":core:media").projectDir = file("core-media")
project(":core:database").projectDir = file("core-database")
project(":core:datastore").projectDir = file("core-datastore")
project(":core:security").projectDir = file("core-security")
project(":feature:auth").projectDir = file("feature-auth")
project(":feature:profile").projectDir = file("feature-profile")
project(":feature:assessment").projectDir = file("feature-assessment")
project(":feature:discovery").projectDir = file("feature-discovery")
project(":feature:matching").projectDir = file("feature-matchmaking")
project(":feature:battle").projectDir = file("feature-battle")
project(":feature:history").projectDir = file("feature-history")
project(":feature:safety").projectDir = file("feature-safety")
project(":feature:privacy").projectDir = file("feature-privacy")
project(":feature:session").projectDir = file("feature-session")
project(":feature:settings").projectDir = file("feature-settings")
