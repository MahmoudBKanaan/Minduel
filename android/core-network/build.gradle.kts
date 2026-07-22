plugins { id("minduel.android.library") }

dependencies {
    implementation(project(":core-common"))
    implementation(project(":core:model"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.retrofit.core)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp.core)
    implementation(libs.okhttp.logging)
    testImplementation(libs.junit4)
    androidTestImplementation(libs.androidx.test.junit)
}

