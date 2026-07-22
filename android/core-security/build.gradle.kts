plugins { id("minduel.android.library") }
dependencies {
    implementation(project(":core-common"))
    implementation(project(":core:model"))
    testImplementation(libs.junit4)
    androidTestImplementation(libs.androidx.test.junit)
}

