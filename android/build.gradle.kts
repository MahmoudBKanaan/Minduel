plugins {
    id("com.android.application") version "9.3.0" apply false
    id("com.android.library") version "9.3.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.10" apply false
    id("com.google.devtools.ksp") version "2.3.9" apply false
    id("com.google.dagger.hilt.android") version "2.59.2" apply false
    alias(libs.plugins.dependency.analysis)
    alias(libs.plugins.binary.compatibility.validator)
}

dependencyAnalysis {
    issues {
        all {
            onAny { severity("fail") }
        }
    }
}

apiValidation {
    ignoredProjects.addAll(
        listOf(
            "app",
            "build-logic",
            "auth",
            "assessment",
            "discovery",
            "matching",
            "battle",
            "history",
            "safety",
            "privacy",
            "session",
            "settings",
            "profile",
            "feature-startup",
            "feature-language",
            "feature-onboarding",
            "feature-consent",
        ),
    )
}
