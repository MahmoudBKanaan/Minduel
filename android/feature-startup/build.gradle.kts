plugins { id("minduel.android.feature") }

val syncStartupHero by tasks.registering(Copy::class) {
    from(rootProject.file("Assests/01 LoadingScreen/HeroImage-01.webp"))
    into(layout.projectDirectory.dir("src/main/res/drawable-nodpi"))
    rename { "startup_hero.webp" }
}

tasks.matching { it.name == "preBuild" }.configureEach {
    dependsOn(syncStartupHero)
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:designsystem"))
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    testImplementation(libs.junit4)
    androidTestImplementation(libs.androidx.test.junit)
}
