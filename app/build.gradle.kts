import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val releaseVersion = Properties().apply {
    rootProject.file("version.properties").inputStream().use { load(it) }
}
val updaterApiUrl = providers.gradleProperty("nexo.test.updateApiUrl")
    .orElse("https://api.github.com/repos/matiascaggiano740-sudo/nexo/releases/latest")
    .get()
val allowTestCleartext = providers.gradleProperty("nexo.test.allowCleartext").orElse("false").get()
val allowTestLoopbackHttp = providers.gradleProperty("nexo.test.allowLoopbackHttp").orElse("false").get().toBoolean()
val testVersionCode = providers.gradleProperty("nexo.test.versionCode").orNull
val testVersionName = providers.gradleProperty("nexo.test.versionName").orNull
require((testVersionCode == null) == (testVersionName == null)) {
    "nexo.test.versionCode and nexo.test.versionName must be supplied together"
}
val releaseOverrideCode = providers.gradleProperty("nexo.release.versionCode").orNull
val releaseOverrideName = providers.gradleProperty("nexo.release.versionName").orNull
require((releaseOverrideCode == null) == (releaseOverrideName == null)) {
    "nexo.release.versionCode and nexo.release.versionName must be supplied together"
}
val configuredVersionCode = (testVersionCode ?: releaseOverrideCode ?: releaseVersion.getProperty("VERSION_CODE")).toInt()
val configuredVersionName = testVersionName ?: releaseOverrideName ?: releaseVersion.getProperty("VERSION_NAME")
val signDebugWithReleaseForOtaTest = providers.gradleProperty("nexo.test.signDebugWithRelease")
    .orElse("false").get().toBoolean()
val dynamicReleaseVersionRequested = releaseOverrideCode != null || releaseOverrideName != null
require(!dynamicReleaseVersionRequested || (testVersionCode == null && testVersionName == null)) {
    "Dynamic Release version cannot be combined with test version overrides"
}
val forbiddenTestOverrides = listOf(
    "nexo.test.versionCode", "nexo.test.versionName", "nexo.test.signDebugWithRelease",
    "nexo.test.updateApiUrl", "nexo.test.allowCleartext", "nexo.test.allowLoopbackHttp"
).filter { providers.gradleProperty(it).isPresent }
val releaseVersionOverrides = listOf("nexo.release.versionCode", "nexo.release.versionName")
    .filter { providers.gradleProperty(it).isPresent }
val explicitReleaseTaskGraph = gradle.startParameter.taskNames.any { taskName ->
    taskName.substringAfterLast(":") == "assembleRelease" || taskName.substringAfterLast(":") == "bundleRelease"
}
require(releaseVersionOverrides.isEmpty() || explicitReleaseTaskGraph) {
    "Release version overrides may only be used by explicit assembleRelease/bundleRelease tasks"
}
require(forbiddenTestOverrides.isEmpty() || !explicitReleaseTaskGraph) {
    "Test-only Gradle properties ${forbiddenTestOverrides.joinToString()} cannot be used in a Release/bundle task graph; use version.properties-derived Release identity"
}

android {
    namespace = "com.nexo.launcher"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.nexo.launcher"
        minSdk = 26
        targetSdk = 36
        versionCode = configuredVersionCode
        versionName = configuredVersionName
        manifestPlaceholders["nexoAllowTestCleartext"] = allowTestCleartext
        buildConfigField("String", "NEXO_RELEASES_API_URL", "\"$updaterApiUrl\"")
        buildConfigField("boolean", "NEXO_ALLOW_TEST_LOOPBACK_HTTP", allowTestLoopbackHttp.toString())
        buildConfigField("String", "NEXO_SUPABASE_URL", "\"https://plakhugiqzbcheeqzqms.supabase.co\"")
        buildConfigField("String", "NEXO_SUPABASE_PUBLISHABLE_KEY", "\"${providers.gradleProperty("nexo.supabase.publishableKey").orElse("sb_publishable_nS37NCkQMROKUyk7CrQQvA_a_U8UUMW").get()}\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Signing secrets are required only for a task graph that actually signs an APK.
    // Ordinary help, unit tests, and instrumented debug tests must remain secret-free.
    val requestedTaskNames = gradle.startParameter.taskNames.map { it.substringAfterLast(":") }
    val signingRequested = requestedTaskNames.any { it in setOf("assembleRelease", "bundleRelease") } ||
        (signDebugWithReleaseForOtaTest && requestedTaskNames.any { it in setOf("assembleDebug", "assembleDebugAndroidTest") })
    val storePassword = System.getenv("NEXO_STORE_PASSWORD")
    val keyPassword = System.getenv("NEXO_KEY_PASSWORD")
    if (signingRequested) {
        require(!storePassword.isNullOrBlank()) { "NEXO_STORE_PASSWORD is required for signed APK tasks" }
        require(!keyPassword.isNullOrBlank()) { "NEXO_KEY_PASSWORD is required for signed APK tasks" }
        require(rootProject.file("nexo-release-final.p12").isFile) { "nexo-release-final.p12 is required for signed APK tasks" }
    }

    signingConfigs {
        create("release") {
            storeFile = rootProject.file("nexo-release-final.p12")
            storeType = "PKCS12"
            this.storePassword = storePassword
            keyAlias = "nexo"
            this.keyPassword = keyPassword
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
            // Release variants must never inherit loopback HTTP test configuration.
            manifestPlaceholders["nexoAllowTestCleartext"] = "false"
            buildConfigField("boolean", "NEXO_ALLOW_TEST_LOOPBACK_HTTP", "false")
        }
        getByName("debug") {
            if (signDebugWithReleaseForOtaTest) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.04.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.04.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// Fail closed if any Release output is configured to allow cleartext/loopback HTTP.
val verifyReleaseHttpSafety by tasks.registering {
    dependsOn("processReleaseMainManifest", "generateReleaseBuildConfig")
    doLast {
        val buildConfigRoot = layout.buildDirectory.dir("generated/source/buildConfig/release").get().asFile
        val buildConfig = buildConfigRoot.walkTopDown().firstOrNull { it.isFile && it.name == "BuildConfig.java" }
            ?: error("Release BuildConfig.java was not generated")
        val buildConfigText = buildConfig.readText()
        check(Regex("NEXO_ALLOW_TEST_LOOPBACK_HTTP\\s*=\\s*false").containsMatchIn(buildConfigText)) {
            "Release BuildConfig enables NEXO_ALLOW_TEST_LOOPBACK_HTTP"
        }
        check(buildConfigText.contains("NEXO_RELEASES_API_URL = \"https://api.github.com/repos/matiascaggiano740-sudo/nexo/releases/latest\"")) {
            "Release updater endpoint is not the production HTTPS endpoint"
        }

        val manifestRoot = layout.buildDirectory.dir("intermediates/merged_manifest/release").get().asFile
        val manifests = manifestRoot.walkTopDown().filter { it.isFile && it.name == "AndroidManifest.xml" }.toList()
        check(manifests.isNotEmpty()) { "Merged Release manifest was not generated" }
        manifests.forEach { manifest ->
            val manifestText = manifest.readText()
            check(Regex("android:usesCleartextTraffic\\s*=\\s*\"false\"").containsMatchIn(manifestText)) {
                "Release manifest allows cleartext traffic: ${manifest.path}"
            }
        }
    }
}

// A release APK is built only after the real Kotlin home-grid tests pass.
tasks.configureEach {
    if (name == "assembleRelease") {
        dependsOn("testReleaseUnitTest")
        dependsOn("compileDebugAndroidTestKotlin")
        dependsOn(verifyReleaseHttpSafety)
    }
}
