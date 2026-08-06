/**
 * Baseline Profile generator (ticket 2251).
 * Routes: startup, home, assessment, competition discovery, battle.
 *
 * Included from minduel/android/settings.gradle.kts as :baselineprofile
 */
plugins {
    id("com.android.test")
    id("androidx.baselineprofile")
}

android {
    namespace = "com.minduel.baselineprofile"
    compileSdk = 36

    defaultConfig {
        minSdk = 28
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        missingDimensionStrategy("distribution", "production")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    targetProjectPath = ":app"
}

baselineProfile {
    useConnectedDevices = true
}

dependencies {
    implementation("androidx.test.ext:junit:1.2.1")
    implementation("androidx.test.espresso:espresso-core:3.6.1")
    implementation("androidx.test.uiautomator:uiautomator:2.3.0")
    implementation("androidx.benchmark:benchmark-macro-junit4:1.4.1")
    implementation("androidx.baselineprofile:baselineprofile:1.4.1")
}
