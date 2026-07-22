plugins {
    `kotlin-dsl`
}

group = "com.minduel.buildlogic"

kotlin {
    jvmToolchain(25)
}

dependencies {
    implementation(libs.android.gradle.plugin)
    implementation(libs.kotlin.gradle.plugin)
    implementation(libs.ksp.gradle.plugin)
    implementation(libs.hilt.gradle.plugin)
    implementation(libs.detekt.gradle.plugin)
    implementation(libs.ktlint.gradle.plugin)
    testImplementation(gradleTestKit())
    testImplementation(libs.junit4)
}

gradlePlugin {
    plugins {
        register("minduelAndroidApplication") {
            id = "minduel.android.application"
            implementationClass = "com.minduel.buildlogic.MinduelAndroidApplicationConventionPlugin"
        }
        register("minduelKotlinLibrary") {
            id = "minduel.kotlin.library"
            implementationClass = "com.minduel.buildlogic.MinduelKotlinLibraryConventionPlugin"
        }
        register("minduelAndroidLibrary") {
            id = "minduel.android.library"
            implementationClass = "com.minduel.buildlogic.MinduelAndroidLibraryConventionPlugin"
        }
        register("minduelAndroidCompose") {
            id = "minduel.android.compose"
            implementationClass = "com.minduel.buildlogic.MinduelAndroidComposeConventionPlugin"
        }
        register("minduelAndroidHilt") {
            id = "minduel.android.hilt"
            implementationClass = "com.minduel.buildlogic.MinduelAndroidHiltConventionPlugin"
        }
        register("minduelAndroidRoom") {
            id = "minduel.android.room"
            implementationClass = "com.minduel.buildlogic.MinduelAndroidRoomConventionPlugin"
        }
        register("minduelAndroidTest") {
            id = "minduel.android.test"
            implementationClass = "com.minduel.buildlogic.MinduelAndroidTestConventionPlugin"
        }
        register("minduelQuality") {
            id = "minduel.quality"
            implementationClass = "com.minduel.buildlogic.MinduelQualityConventionPlugin"
        }
        register("minduelAndroidLibraryCompose") {
            id = "minduel.android.library.compose"
            implementationClass = "com.minduel.buildlogic.MinduelAndroidLibraryComposeConventionPlugin"
        }
        register("minduelAndroidLibraryPersistence") {
            id = "minduel.android.library.persistence"
            implementationClass = "com.minduel.buildlogic.MinduelAndroidPersistenceConventionPlugin"
        }
        register("minduelAndroidFeature") {
            id = "minduel.android.feature"
            implementationClass = "com.minduel.buildlogic.MinduelAndroidFeatureConventionPlugin"
        }
    }
}
