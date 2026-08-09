plugins { id("minduel.android.library") }

dependencies {
    implementation(project(":core-common"))
    implementation(project(":core:model"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp.core)
    testImplementation(libs.junit4)
    androidTestImplementation(libs.androidx.test.junit)
}
