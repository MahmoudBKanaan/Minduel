/**
 * Minduel Android Macrobenchmark module (ticket 2250).
 * KB §30.5 / §30.2 — startup, canvas rendering, assessment scroll, battle recomposition.
 *
 * Included from minduel/android/settings.gradle.kts as :macrobenchmark
 * Target app: :app (production flavour).
 */
plugins {
    id("com.android.test")
}

android {
    namespace = "com.minduel.macrobenchmark"
    compileSdk = 37

    defaultConfig {
        minSdk = 28
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        missingDimensionStrategy("distribution", "production")
        missingDimensionStrategy("layoutQa", "standardLayout")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    targetProjectPath = ":app"
    experimentalProperties["android.experimental.self-instrumenting"] = true

    buildTypes {
        create("benchmark") {
            isDebuggable = true
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("benchmark")
        }
    }
}

dependencies {
    implementation("androidx.test.ext:junit:1.2.1")
    implementation("androidx.test.espresso:espresso-core:3.6.1")
    implementation("androidx.test.uiautomator:uiautomator:2.3.0")
    implementation("androidx.benchmark:benchmark-macro-junit4:1.3.4")
    implementation("androidx.benchmark:benchmark-common:1.3.4")
}

androidComponents {
    beforeVariants(selector().all()) { variant ->
        // Only the benchmark build type is executed for macrobenchmarks.
        variant.enable = variant.buildType == "benchmark"
    }
}
