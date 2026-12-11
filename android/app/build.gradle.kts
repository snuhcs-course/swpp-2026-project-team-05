import java.util.Properties
import org.gradle.api.tasks.testing.Test
import org.gradle.testing.jacoco.plugins.JacocoTaskExtension
import org.gradle.testing.jacoco.tasks.JacocoReport

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    jacoco
}

jacoco {
    toolVersion = "0.8.13"
}

// Firebase telemetry (specs/features/telemetry.md: Analytics, Crashlytics for crashes and ANRs, Performance Monitoring
// for app start and HTTP response times) starts when app/google-services.json exists. The team's file is in git, so
// every build of this repository sends telemetry to the team project; delete the file locally to build without it.
if (file("google-services.json").isFile) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
    apply(plugin = "com.google.firebase.firebase-perf")
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val backendBaseUrl = providers.gradleProperty("framelessBackendUrl").orNull
    ?: localProperties.getProperty("framelessBackendUrl")
    ?: "https://frameless-team05-api.vercel.app"
val reportEmail = (providers.gradleProperty("framelessReportEmail").orNull
    ?: localProperties.getProperty("framelessReportEmail")
    ?: "najaga0403@gmail.com").filter { it.isLetterOrDigit() || it in "@._+-" }
val kakaoNativeKey = (providers.gradleProperty("framelessKakaoNativeKey").orNull
    ?: localProperties.getProperty("framelessKakaoNativeKey") ?: "").trim()
require(kakaoNativeKey.isEmpty() || kakaoNativeKey.matches(Regex("[a-fA-F0-9]{32}"))) {
    "framelessKakaoNativeKey must be a native app key"
}

// Existing ONE Store certificate is preserved outside git. Pass an external keystore.properties
// using -PframelessSigning=<path> or the ignored local.properties entry. Debug builds need no release key.
val signingFile = (providers.gradleProperty("framelessSigning").orNull
    ?: localProperties.getProperty("framelessSigning"))
    ?.let { file(it) }
    ?: rootProject.file("release/keystore.properties")
val signingProperties = signingFile.takeIf { it.isFile }
    ?.let { source -> Properties().apply { source.inputStream().use { load(it) } } }

android {
    namespace = "com.swpp.team5.frameless"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.swpp.team5.frameless"
        minSdk = 26
        targetSdk = 37
        versionCode = providers.gradleProperty("framelessVersionCode").orNull?.let {
            it.toIntOrNull()?.takeIf { code -> code in 1..2100000000 }
                ?: error("framelessVersionCode must be a positive valid Android version code")
        } ?: 10
        versionName = "1.0.0"

        buildConfigField("String", "BACKEND_BASE_URL", "\"${backendBaseUrl.replace("\\", "\\\\").replace("\"", "\\\"")}\"")
        // MY → 문제 신고 sends to this address (specs/features/problem-report.md); empty hides the item.
        buildConfigField("String", "REPORT_EMAIL", "\"$reportEmail\"")
        buildConfigField("String", "KAKAO_NATIVE_KEY", "\"$kakaoNativeKey\"")
        manifestPlaceholders["kakaoRedirectScheme"] = if (kakaoNativeKey.isEmpty()) "frameless-kakao-disabled" else "kakao$kakaoNativeKey"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        javaCompileOptions {
            annotationProcessorOptions {
                argument("room.schemaLocation", "$projectDir/schemas")
                argument("room.incremental", "true")
            }
        }
    }

    signingConfigs {
        if (signingProperties != null) {
            create("release") {
                storeFile = signingFile.parentFile.resolve(signingProperties.getProperty("storeFile"))
                storePassword = signingProperties.getProperty("storePassword")
                keyAlias = signingProperties.getProperty("keyAlias")
                keyPassword = signingProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Performance Monitoring rewrites network calls; in JVM unit tests (testDebugUnitTest) the rewritten code
            // needs the Android runtime and fails, so debug builds are not instrumented. Release keeps HTTP traces.
            if (file("google-services.json").isFile) {
                configure<com.google.firebase.perf.plugin.FirebasePerfExtension> { setInstrumentationEnabled(false) }
            }
        }
        release {
            if (signingProperties != null) {
                signingConfig = signingConfigs.getByName("release")
            }
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }
    sourceSets.getByName("test").resources.srcDir("schemas")
}

val robolectricRuntime = configurations.create("robolectricRuntime") {
    isCanBeConsumed = false
    isCanBeResolved = true
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation("androidx.compose.material:material-icons-core")
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation("androidx.core:core-splashscreen:1.2.0")
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation("androidx.security:security-crypto:1.1.0")
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    // 1.2.x requires Kotlin 2.4 metadata; keep the supported Credential Manager API on our Kotlin 2.2 toolchain.
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("com.kakao.sdk:v2-user:2.26.0")
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("io.coil-kt.coil3:coil-compose:3.3.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.3.0")
    implementation(platform("com.google.firebase:firebase-bom:34.10.0"))
    implementation("com.google.firebase:firebase-analytics")
    implementation("com.google.firebase:firebase-crashlytics")
    implementation("com.google.firebase:firebase-perf")
    annotationProcessor("androidx.room:room-compiler:2.8.5")
    testImplementation("androidx.room:room-testing:2.8.5")
    testImplementation("androidx.test:core:1.7.0")
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    // AI-assisted tests parse real JSON on the host JVM instead of Android's placeholder org.json classes.
    testImplementation("org.json:json:20240303")
    testImplementation("org.robolectric:robolectric:4.17")
    add(robolectricRuntime.name, "org.robolectric:android-all-instrumented:15-robolectric-13954326-i7")
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

val robolectricRuntimeDirectory = layout.buildDirectory.dir("robolectric-runtime")
val prepareRobolectricRuntime by tasks.registering(Copy::class) {
    from(robolectricRuntime)
    into(robolectricRuntimeDirectory)
}

tasks.withType<Test>().configureEach {
    // Resolve the Android runtime through Gradle before the tests start. This
    // keeps Robolectric's separate HTTP fetcher out of the CI critical path.
    dependsOn(prepareRobolectricRuntime)
    systemProperty(
        "robolectric.dependency.dir",
        robolectricRuntimeDirectory.get().asFile.absolutePath,
    )

    // Robolectric loads Android production classes through a sandbox classloader.
    extensions.configure<JacocoTaskExtension> {
        isIncludeNoLocationClasses = true
        excludes = listOf("jdk.internal.*")
    }
}

// AI-assisted coverage task: report JVM unit-test coverage for Android production classes.
tasks.register<JacocoReport>("jacocoDebugUnitTestReport") {
    dependsOn("testDebugUnitTest")
    classDirectories.setFrom(fileTree(layout.buildDirectory.dir(
        "intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes"
    )) {
        exclude("**/BuildConfig.class", "**/R.class", "**/R$*.class")
    })
    sourceDirectories.setFrom(files("src/main/java"))
    executionData.setFrom(layout.buildDirectory.file("jacoco/testDebugUnitTest.exec"))
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}

// Never deliver an unsigned release when an operator forgot its external signing path.
abstract class ValidateReleaseSigningMaterial : DefaultTask() {
    @get:org.gradle.api.tasks.Input
    abstract val signingAvailable: org.gradle.api.provider.Property<Boolean>

    @org.gradle.api.tasks.TaskAction
    fun validateSigning() {
        check(signingAvailable.get()) {
            "Release signing is unavailable. Set -PframelessSigning=/private/path/keystore.properties."
        }
    }
}
val validateReleaseSigningMaterial = tasks.register<ValidateReleaseSigningMaterial>("validateReleaseSigningMaterial") {
    signingAvailable.set(signingProperties != null)
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    dependsOn(validateReleaseSigningMaterial)
}
