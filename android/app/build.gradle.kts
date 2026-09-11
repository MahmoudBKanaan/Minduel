plugins {
    id("minduel.android.application")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    // Device E2E must exercise the same debuggable TLS/local-service variant that is installed
    // for local acceptance, rather than the emulator-only cleartext debug defaults.
    testBuildType = "localReview"
    // distribution = production|academic; layoutQa = default|rtlTest (ticket 2324)
    flavorDimensions += listOf("distribution", "layoutQa")
    productFlavors {
        create("production") {
            dimension = "distribution"
            isDefault = true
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
            buildConfigField("String", "API_BASE_URL", "\"http://127.0.0.1:8088/\"")
            buildConfigField("String", "WEBSOCKET_URL", "\"ws://127.0.0.1:8088/ws/battles\"")
            buildConfigField("String", "LIVEKIT_SIGNAL_URL", "\"ws://127.0.0.1:7880\"")
            buildConfigField("String", "TURN_ICE_URLS", "\"turn:127.0.0.1:3478\"")
            buildConfigField("String", "LOCAL_TOPOLOGY", "\"USB_REVERSE\"")
            buildConfigField("boolean", "ALLOW_LOCAL_CLEARTEXT", "true")
            buildConfigField("boolean", "ENABLE_NETWORK_LOGGING", "true")
            buildConfigField("boolean", "ENABLE_LIVE_AUDIO", "true")
            buildConfigField("boolean", "ENABLE_LOCAL_IDENTITY_PROVIDER", "true")
            buildConfigField("String", "API_DNS_OVERRIDE", "\"\"")
        }
        getByName("release") {
            val apiBaseUrl =
                providers
                    .gradleProperty("MINDUEL_API_BASE_URL")
                    .orElse("https://api.minduel.invalid/")
            val websocketUrl =
                providers
                    .gradleProperty("MINDUEL_WEBSOCKET_URL")
                    .orElse("wss://api.minduel.invalid/ws/battles")
            val liveKitUrl =
                providers
                    .gradleProperty("MINDUEL_LIVEKIT_SIGNAL_URL")
                    .orElse("wss://livekit.minduel.invalid")
            val turnUrls =
                providers
                    .gradleProperty("MINDUEL_TURN_ICE_URLS")
                    .orElse("turns:turn.minduel.invalid:5349")
            buildConfigField("String", "API_BASE_URL", "\"${apiBaseUrl.get()}\"")
            buildConfigField("String", "WEBSOCKET_URL", "\"${websocketUrl.get()}\"")
            buildConfigField("String", "LIVEKIT_SIGNAL_URL", "\"${liveKitUrl.get()}\"")
            buildConfigField("String", "TURN_ICE_URLS", "\"${turnUrls.get()}\"")
            buildConfigField("String", "LOCAL_TOPOLOGY", "\"REMOTE\"")
            buildConfigField("boolean", "ALLOW_LOCAL_CLEARTEXT", "false")
            buildConfigField("boolean", "ENABLE_NETWORK_LOGGING", "false")
            buildConfigField("boolean", "ENABLE_LIVE_AUDIO", "true")
            buildConfigField("boolean", "ENABLE_LOCAL_IDENTITY_PROVIDER", "false")
            buildConfigField("String", "API_DNS_OVERRIDE", "\"\"")
        }
        create("benchmark") {
            initWith(getByName("release"))
            isDebuggable = false
            isProfileable = true
            isMinifyEnabled = true
            isShrinkResources = true
            applicationIdSuffix = ".benchmark"
            versionNameSuffix = "-benchmark"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            buildConfigField("String", "API_BASE_URL", "\"http://127.0.0.1:8088/\"")
            buildConfigField("String", "WEBSOCKET_URL", "\"ws://127.0.0.1:8088/ws/battles\"")
            buildConfigField("String", "LIVEKIT_SIGNAL_URL", "\"ws://127.0.0.1:7880\"")
            buildConfigField("String", "TURN_ICE_URLS", "\"turn:127.0.0.1:3478\"")
            buildConfigField("String", "LOCAL_TOPOLOGY", "\"USB_REVERSE\"")
            buildConfigField("boolean", "ALLOW_LOCAL_CLEARTEXT", "true")
            buildConfigField("boolean", "ENABLE_NETWORK_LOGGING", "false")
            buildConfigField("boolean", "ENABLE_LIVE_AUDIO", "true")
            buildConfigField("boolean", "ENABLE_LOCAL_IDENTITY_PROVIDER", "true")
            buildConfigField("String", "API_DNS_OVERRIDE", "\"\"")
        }
        create("localReview") {
            initWith(getByName("release"))
            isDebuggable = true
            isMinifyEnabled = false
            isShrinkResources = false
            applicationIdSuffix = ".review"
            versionNameSuffix = "-local-review"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            val apiBaseUrl =
                providers
                    .gradleProperty("MINDUEL_LOCAL_API_BASE_URL")
                    .orElse("https://api.minduel.local/")
            buildConfigField("String", "API_BASE_URL", "\"${apiBaseUrl.get()}\"")
            buildConfigField("String", "WEBSOCKET_URL", "\"wss://api.minduel.local/ws/battles\"")
            buildConfigField("String", "LIVEKIT_SIGNAL_URL", "\"wss://livekit.minduel.local\"")
            buildConfigField(
                "String",
                "TURN_ICE_URLS",
                "\"turn:turn.minduel.local:3478,turns:turn.minduel.local:5349\"",
            )
            buildConfigField("String", "LOCAL_TOPOLOGY", "\"LOCAL_TLS\"")
            buildConfigField("boolean", "ALLOW_LOCAL_CLEARTEXT", "false")
            buildConfigField("boolean", "ENABLE_NETWORK_LOGGING", "true")
            buildConfigField("boolean", "ENABLE_LIVE_AUDIO", "true")
            buildConfigField("boolean", "ENABLE_LOCAL_IDENTITY_PROVIDER", "true")
            buildConfigField("String", "API_DNS_OVERRIDE", "\"\"")
        }
        create("localLanReview") {
            initWith(getByName("localReview"))
            isDebuggable = true
            isMinifyEnabled = false
            isShrinkResources = false
            applicationIdSuffix = ".lan"
            versionNameSuffix = "-lan-review"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("localReview", "release")
            val apiBaseUrl =
                providers
                    .gradleProperty("MINDUEL_LAN_API_BASE_URL")
                    .orElse("https://api.minduel.local:8443/")
            val websocketUrl =
                providers
                    .gradleProperty("MINDUEL_LAN_WEBSOCKET_URL")
                    .orElse("wss://api.minduel.local:8443/ws/battles")
            val liveKitUrl =
                providers
                    .gradleProperty("MINDUEL_LAN_LIVEKIT_SIGNAL_URL")
                    .orElse("wss://livekit.minduel.local")
            val turnUrls =
                providers
                    .gradleProperty("MINDUEL_LAN_TURN_ICE_URLS")
                    .orElse("turn:turn.minduel.local:3478,turns:turn.minduel.local:5349")
            buildConfigField("String", "API_BASE_URL", "\"${apiBaseUrl.get()}\"")
            buildConfigField("String", "WEBSOCKET_URL", "\"${websocketUrl.get()}\"")
            buildConfigField("String", "LIVEKIT_SIGNAL_URL", "\"${liveKitUrl.get()}\"")
            buildConfigField("String", "TURN_ICE_URLS", "\"${turnUrls.get()}\"")
            buildConfigField("String", "LOCAL_TOPOLOGY", "\"PHYSICAL_LAN\"")
            buildConfigField("boolean", "ALLOW_LOCAL_CLEARTEXT", "false")
            buildConfigField("boolean", "ENABLE_NETWORK_LOGGING", "true")
            buildConfigField("boolean", "ENABLE_LIVE_AUDIO", "true")
            // USB debugging provides a deterministic TLS tunnel even when the LAN DNS
            // server cannot resolve the development-only Minduel hostname.
            buildConfigField("String", "API_DNS_OVERRIDE", "\"127.0.0.1\"")
        }
    }
    sourceSets.named("localLanReview") {
        res.srcDir(rootProject.layout.projectDirectory.dir("../build/local-android-res"))
    }
    lint {
        // The repository intentionally keeps a curated, cross-screen asset and
        // string catalogue. Release resource shrinking removes entries that a
        // given distribution does not reference.
        // minSdk 28 always selects the adaptive anydpi launcher resources; the
        // density round PNGs remain only as harmless tooling/device fallbacks.
        disable += setOf("UnusedResources", "IconDuplicates", "IconLauncherShape", "IconXmlAndPng")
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
    implementation(project(":core:database"))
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
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.hilt.android)
    implementation(libs.okhttp.core)
    implementation(libs.androidx.room.runtime)
    implementation(libs.kotlinx.serialization.json)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    add("localReviewImplementation", libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit4)
    testImplementation(libs.mockk)
    testImplementation(libs.turbine)
    testImplementation(project(":core-testing"))

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)

    ksp(libs.hilt.compiler)

    // Installs the reviewed baseline profile on Android versions that do not
    // natively consume it from the APK at install time.
    implementation(libs.androidx.profileinstaller)
}

// Android Studio assembles the APK and then performs its own install, bypassing
// install-android-debug.ps1. Restore the USB reverse routes after every ordinary
// debug assembly so a physical device can still reach the workstation backend.
val repairAndroidBackendConnection by tasks.registering(Exec::class) {
    group = "minduel local development"
    description = "Restores the ADB reverse tunnels required by the physical-device debug build."

    val repairScript = rootProject.layout.projectDirectory.file("../repair-android-backend-connection.ps1")
    onlyIf {
        System.getProperty("os.name").startsWith("Windows", ignoreCase = true) &&
            repairScript.asFile.isFile
    }
    workingDir(rootProject.layout.projectDirectory.dir(".."))
    commandLine(
        "powershell.exe",
        "-NoProfile",
        "-ExecutionPolicy",
        "Bypass",
        "-File",
        repairScript.asFile.absolutePath,
        "-DeviceWaitSeconds",
        "0",
    )
    isIgnoreExitValue = true
    doLast {
        if (executionResult.get().exitValue != 0) {
            logger.warn(
                "Minduel USB tunnel repair was skipped or failed. " +
                    "Connect and authorize the phone, then run repair-android-backend-connection.ps1.",
            )
        }
    }
}

tasks.matching {
    it.name.startsWith("assemble") && it.name.endsWith("Debug")
}.configureEach {
    finalizedBy(repairAndroidBackendConnection)
}
