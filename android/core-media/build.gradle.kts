plugins { id("minduel.android.library") }

dependencies {
    implementation(project(":core-common"))
    implementation(project(":core:model"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.livekit.android)
    testImplementation(libs.junit4)
    androidTestImplementation(libs.androidx.test.junit)
}

