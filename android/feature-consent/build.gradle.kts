plugins { id("minduel.android.feature") }
dependencies {
    implementation(project(":core-common"))
    implementation(project(":core:model"))
    testImplementation(libs.junit4)
    androidTestImplementation(libs.androidx.test.junit)
}

