plugins { id("minduel.android.library") }
dependencies {
    api(project(":core-common"))
    api(project(":core:model"))
    api(libs.junit4)
    api(libs.kotlinx.coroutines.core)
    api(libs.turbine)
    testImplementation(libs.junit4)
    androidTestImplementation(libs.androidx.test.junit)
}

