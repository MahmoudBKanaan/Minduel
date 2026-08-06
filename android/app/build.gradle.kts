plugins {
    id("minduel.android.application")
}

android {
    // distribution = production|academic; layoutQa = default|rtlTest (ticket 2324)
    flavorDimensions += listOf("distribution", "layoutQa")
    productFlavors {
        create("production") {
            dimension = "distribution"
        }
        create("academic") {
            dimension = "distribution"
            applicationIdSuffix = ".academic"
            versionNameSuffix = "-academic"
        }
        create("standardLayout") {
            dimension = "layoutQa"
            isDefault = true
        }
        // Forces Arabic RTL regardless of device locale (KB §34 bilingual QA).
        create("rtlTest") {
            dimension = "layoutQa"
            applicationIdSuffix = ".rtl"
            versionNameSuffix = "-rtl"
            buildConfigField("boolean", "FORCE_ARABIC_RTL", "true")
            resValue("bool", "force_arabic_rtl", "true")
        }
    }
    buildFeatures {
        buildConfig = true
        resValues = true
    }
    // Both supported languages ship in the base APK because users can switch
    // between English and Arabic without a Play Core download round-trip.
    bundle {
        language {
            enableSplit = false
        }
    }
    buildTypes {
        getByName("debug") {
            buildConfigField("String", "API_BASE_URL", "\"http://10.0.2.2:8080/\"")
            buildConfigField("boolean", "ALLOW_LOCAL_CLEARTEXT", "true")
        }
        getByName("release") {
            val apiBaseUrl = providers.gradleProperty("MINDUEL_API_BASE_URL")
                .orElse("https://api.minduel.invalid/")
            buildConfigField("String", "API_BASE_URL", "\"${apiBaseUrl.get()}\"")
            buildConfigField("boolean", "ALLOW_LOCAL_CLEARTEXT", "false")
        }
        create("localReview") {
            initWith(getByName("release"))
            applicationIdSuffix = ".review"
            versionNameSuffix = "-local-review"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            val apiBaseUrl = providers.gradleProperty("MINDUEL_LOCAL_API_BASE_URL")
                .orElse("https://api.minduel.local/")
            buildConfigField("String", "API_BASE_URL", "\"${apiBaseUrl.get()}\"")
            buildConfigField("boolean", "ALLOW_LOCAL_CLEARTEXT", "false")
        }
    }
    lint {
        // The repository intentionally keeps a curated, cross-screen asset and
        // string catalogue. Release resource shrinking removes entries that a
        // given distribution does not reference.
        disable += setOf("UnusedResources", "IconDuplicates")
    }
}

dependencies {
    implementation(project(":core-common"))
    implementation(project(":core:model"))
    implementation(project(":core:network"))
    implementation(project(":core:realtime"))
    implementation(project(":core:media"))
    implementation(project(":core:security"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:datastore"))
    implementation(project(":feature:auth"))
    implementation(project(":feature:assessment"))
    implementation(project(":feature:discovery"))
    implementation(project(":feature:matching"))
    implementation(project(":feature:battle"))
    implementation(project(":feature:history"))
    implementation(project(":feature:safety"))
    implementation(project(":feature:privacy"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:profile"))
    implementation(project(":feature-startup"))
    implementation(project(":feature-language"))
    implementation(project(":feature-onboarding"))
    implementation(project(":feature-consent"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.hilt.android)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit4)
    testImplementation(libs.mockk)
    testImplementation(libs.turbine)
    testImplementation(project(":core-testing"))

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)

    ksp(libs.hilt.compiler)

    // Ticket 2251 — keep ProfileInstaller available for a reviewed,
    // generated baseline-prof.txt once the AGP 9.3 plugin path is supported.
    implementation(libs.androidx.profileinstaller)
}
