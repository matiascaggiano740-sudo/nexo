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

gradle.taskGraph.addTaskExecutionGraphListener { graph ->
    val releaseOrBundleTasks = graph.allTasks.filter { task ->
        task.name.contains("release", ignoreCase = true) || task.name.contains("bundle", ignoreCase = true)
    }
    if (forbiddenTestOverrides.isNotEmpty() && releaseOrBundleTasks.isNotEmpty()) {
        throw GradleException(
            "Test-only Gradle properties ${forbiddenTestOverrides.joinToString()} cannot be used in a Release/bundle task graph: " +
                releaseOrBundleTasks.joinToString { task -> task.path }
        )
    }
    if (releaseVersionOverrides.isNotEmpty() && releaseOrBundleTasks.isEmpty()) {
        throw GradleException("Release version overrides may only be used by an explicit Release/bundle task graph")
    }
}

android {
    namespace = "com.nexo.launcher"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nexo.launcher"
        minSdk = 26
        targetSdk = 35
        versionCode = configuredVersionCode
        versionName = configuredVersionName
        manifestPlaceholders["nexoAllowTestCleartext"] = allowTestCleartext
        buildConfigField("String", "NEXO_RELEASES_API_URL", "\"$updaterApiUrl\"")
        buildConfigField("boolean", "NEXO_ALLOW_TEST_LOOPBACK_HTTP", allowTestLoopbackHttp.toString())
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            storeFile = rootProject.file("nexo-release-final.p12")
storeType = "PKCS12"
            storePassword = System.getenv("NEXO_STORE_PASSWORD")
                ?: error("Falta NEXO_STORE_PASSWORD")
            keyAlias = "nexo"
            keyPassword = System.getenv("NEXO_KEY_PASSWORD")
                ?: error("Falta NEXO_KEY_PASSWORD")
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
    implementation("cn.lalaki:IconPackManager:8.0")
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
