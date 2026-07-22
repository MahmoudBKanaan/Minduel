plugins { id("minduel.android.feature") }
dependencies {
    implementation(project(":core-common"))
    implementation(project(":core:model"))
    implementation(project(":core:security"))
    implementation(libs.androidx.credentials)
    testImplementation(libs.junit4)
    androidTestImplementation(libs.androidx.test.junit)
}

