plugins {
    id("minduel.android.application")
}

android {
    flavorDimensions += "distribution"
    productFlavors {
        create("production") {
            dimension = "distribution"
        }
        create("academic") {
            dimension = "distribution"
            applicationIdSuffix = ".academic"
            versionNameSuffix = "-academic"
        }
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
    implementation(project(":feature:auth"))
    implementation(project(":feature:assessment"))
    implementation(project(":feature:discovery"))
    implementation(project(":feature:matching"))
    implementation(project(":feature:battle"))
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
}
