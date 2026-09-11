import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

plugins {
    id("com.android.application") version "9.3.0" apply false
    id("com.android.library") version "9.3.0" apply false
    id("com.android.test") version "9.3.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.10" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.4.10" apply false
    id("com.google.devtools.ksp") version "2.3.9" apply false
    id("com.google.dagger.hilt.android") version "2.59.2" apply false
    alias(libs.plugins.dependency.analysis)
    alias(libs.plugins.binary.compatibility.validator)
}

allprojects {
    configurations.configureEach {
        resolutionStrategy.force("org.jetbrains.kotlin:kotlin-metadata-jvm:2.4.10")
    }
}

// Canonical APK used by the local two-device review workflow. The app has two
// flavor dimensions, so expose one stable root task instead of requiring callers
// to know the generated AGP variant name.
tasks.register("assembleLocalReviewDebug") {
    group = "build"
    description = "Assembles the production/standard-layout local-review APK with debug signing."
    dependsOn(":app:assembleProductionStandardLayoutLocalReview")
}

tasks.register("assembleLocalLanReviewDebug") {
    group = "build"
    description = "Assembles the production/standard-layout physical-device LAN review APK."
    dependsOn(":app:assembleProductionStandardLayoutLocalLanReview")
}

tasks.register("validateManifests") {
    group = "verification"
    description = "Enforces Minduel's minimal Android manifest and permission policy."
    val manifests = fileTree(rootDir) { include("**/src/**/AndroidManifest.xml") }
    inputs.files(manifests)
    doLast {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
            setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
        }
        val androidNs = "http://schemas.android.com/apk/res/android"
        val allowedPermissions = setOf(
            "android.permission.INTERNET",
            "android.permission.RECORD_AUDIO",
        )
        val files = manifests.files.sortedBy { it.path }
        check(files.isNotEmpty()) { "No Android manifests found" }
        files.forEach { file ->
            val document = factory.newDocumentBuilder().parse(file)
            val permissions = document.getElementsByTagName("uses-permission")
            repeat(permissions.length) { index ->
                val permission = permissions.item(index).attributes.getNamedItemNS(androidNs, "name")?.nodeValue
                check(permission in allowedPermissions) { "Unapproved permission $permission in $file" }
            }
            val components = listOf("activity", "activity-alias", "service", "receiver", "provider")
            components.forEach { tag ->
                val nodes = document.getElementsByTagName(tag)
                repeat(nodes.length) { index ->
                    val node = nodes.item(index)
                    val exported = node.attributes.getNamedItemNS(androidNs, "exported")?.nodeValue
                    val hasIntentFilter = node.childNodes.let { children ->
                        (0 until children.length).any { children.item(it).nodeName == "intent-filter" }
                    }
                    check(!hasIntentFilter || exported != null) { "$tag with intent-filter lacks explicit exported in $file" }
                }
            }
        }
        val main = factory.newDocumentBuilder().parse(file("app/src/main/AndroidManifest.xml"))
        val application = main.getElementsByTagName("application").item(0)
        check(application.attributes.getNamedItemNS(androidNs, "allowBackup")?.nodeValue == "false")
        check(application.attributes.getNamedItemNS(androidNs, "usesCleartextTraffic")?.nodeValue == "false")
        check(application.attributes.getNamedItemNS(androidNs, "supportsRtl")?.nodeValue == "true")
    }
}

val verifyRasterAssets by tasks.registering(Exec::class) {
    group = "verification"
    description = "Rejects oversized Android raster resources before they reach a device."
    val verifier = rootProject.layout.projectDirectory.file("../tools/verify_android_raster_assets.py")
    inputs.files(fileTree(rootDir) {
        include("**/src/main/res/**/*.webp", "**/src/main/res/**/*.png")
        exclude("**/build/**")
    })
    inputs.file(verifier)
    val python = if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) "py" else "python3"
    commandLine(python, verifier.asFile.absolutePath, rootDir.absolutePath)
}

tasks.matching { it.name == "check" }.configureEach {
    dependsOn(verifyRasterAssets)
}

dependencyAnalysis {
    issues {
        all {
            onAny { severity("fail") }
        }
    }
}

apiValidation {
    ignoredProjects.addAll(
        listOf(
            "app",
            "auth",
            "assessment",
            "discovery",
            "matching",
            "battle",
            "history",
            "safety",
            "privacy",
            "session",
            "settings",
            "profile",
            "feature-startup",
            "feature-language",
            "feature-onboarding",
            "feature-consent",
        ),
    )
}

// Ticket 2173 / KB §31.2 — ViewModel, use-case and repository coverage gates (85% line / 80% branch).
subprojects {
    pluginManager.withPlugin("com.android.library") {
        apply(from = rootProject.file("gradle/minduel-coverage.gradle.kts"))
    }
    pluginManager.withPlugin("com.android.application") {
        apply(from = rootProject.file("gradle/minduel-coverage.gradle.kts"))
    }
}
