import com.android.build.api.variant.FilterConfiguration

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.drdisagree.teledrive"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.drdisagree.teledrive"
        minSdk = 25
        targetSdk = 37
        versionCode = libs.versions.appVersionCode.get().toInt()
        versionName = libs.versions.appVersion.get()

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val splitAbis = providers.gradleProperty("splitAbis").orNull?.toBoolean() ?: true
    val targetAbi = (providers.gradleProperty("abi").orNull
        ?: providers.gradleProperty("android.injected.build.abi").orNull)
        ?.substringBefore(',')
        ?.takeIf { it.isNotBlank() }

    splits {
        abi {
            isEnable = splitAbis || targetAbi != null
            reset()
            if (targetAbi != null) {
                include(targetAbi)
            } else {
                include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            }
            isUniversalApk = splitAbis && targetAbi == null
        }
    }

    val ciKeystore = System.getenv("KEYSTORE_FILE")?.takeIf { it.isNotBlank() }
    signingConfigs {
        create("release") {
            if (ciKeystore != null) {
                storeFile = file(ciKeystore)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        debug {
            if (ciKeystore != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (ciKeystore != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        create("review") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }
}

@Suppress("UnstableApiUsage")
androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            val abi = output.filters
                .find { it.filterType == FilterConfiguration.FilterType.ABI }
                ?.identifier
                ?: "universal"
            val extension = output.outputFileName.get().substringAfterLast('.')
            output.outputFileName.set(
                output.versionName.map { version ->
                    "${rootProject.name}-$version-$abi-${variant.buildType}.$extension"
                }
            )
        }
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":ui"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.google.android.material)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.material3.adaptive)
    implementation(libs.androidx.compose.material3.adaptive.navigation.suite)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    // HTTP client for segmented cloud translation providers (Gemini/OpenAI).
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.service)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(platform(libs.koin.bom))
    implementation(libs.koin.android)
    implementation(libs.koin.compose.viewmodel)
    implementation(libs.koin.androidx.workmanager)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.room.paging)

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.paging.runtime)

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.datasource)
    // NextLib bundles FFmpeg software decoders (HEVC/H.264/VP9 video, AC3/EAC3/
    // DTS/TrueHD audio) and dav1d AV1 for media3. The official media3 FFmpeg
    // extension is audio-only, is not published to Maven, and the CI-built
    // natives targeted API 26, so they could not load on Oculus Go (API 25).
    // Hardware MediaCodec stays first via EXTENSION_RENDERER_MODE_ON.
    implementation(libs.nextlib.media3ext)

    implementation(libs.coil.compose)
    implementation(libs.coil.video)
    implementation(libs.telephoto.zoomable.coil)

    implementation(libs.androidx.biometric)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.exifinterface)
    implementation(libs.zip4j)
    implementation(libs.zxing.core)
    implementation(libs.tdlib)

    testImplementation(libs.junit)
    testImplementation(libs.koin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.androidx.room.testing)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.work.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

// Temporary CI diagnostic annotations (remove after fix)
tasks.withType<Test>().configureEach {
    afterTest { desc, result ->
        if (result.resultType == org.gradle.api.tasks.testing.TestResult.ResultType.FAILURE) {
            println("::error title=TESTFAIL::" + desc.className + "." + desc.name + " | " + (result.exception?.message ?: "").replace("\n", " | ").take(800))
        }
    }
}
gradle.buildFinished {
    val f = failure
    if (f != null) {
        var c: Throwable? = f
        while (c != null) {
            println("::error title=BUILDFAIL::" + (c.message ?: c.toString()).replace("\n", " | ").take(900))
            c = c.cause
        }
    }
}
