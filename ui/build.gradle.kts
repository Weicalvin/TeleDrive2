plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(17)
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    android {
        namespace = "com.drdisagree.teledrive.ui"
        compileSdk = 37
        minSdk = 25
        experimentalProperties["android.experimental.kmp.enableAndroidResources"] = true
    }

    jvm("desktop")

    sourceSets {
        val jvmCommonMain = create("jvmCommonMain") {
            dependsOn(commonMain.get())
            dependencies {
                implementation(libs.zip4j)
            }
        }
        named("androidMain") {
            dependsOn(jvmCommonMain)
            dependencies {
                implementation(libs.androidx.core.ktx)
                implementation(libs.google.android.material)
            }
        }
        named("desktopMain") {
            dependsOn(jvmCommonMain)
        }
        named("desktopTest") {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.cmp.ui.test.junit4)
                implementation(libs.junit)
                implementation(libs.kotlinx.coroutines.test)
            }
        }
        commonMain {
            dependencies {
                api(project(":shared"))
                api(libs.cmp.runtime)
                api(libs.cmp.foundation)
                api(libs.cmp.ui)
                api(libs.cmp.ui.backhandler)
                api(libs.cmp.components.resources)
                api(libs.cmp.material3)
                api(libs.cmp.material.icons.extended)
                api(libs.jb.navigation.compose)
                api(libs.jb.material3.adaptive)
                api(libs.jb.lifecycle.viewmodel.compose)
                api(libs.jb.lifecycle.runtime.compose)
                implementation(project.dependencies.platform(libs.koin.bom))
                api(libs.koin.compose)
                api(libs.koin.compose.viewmodel)
                api(libs.androidx.paging.compose)
                api(libs.coil.compose)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.zxing.core)
                implementation(libs.material.kolor)
            }
        }
    }
}

val composeResourcesWithLegacyCodes = tasks.register<Sync>("composeResourcesWithLegacyCodes") {
    from("src/commonMain/composeResources")
    from("src/commonMain/composeResources/values-id") { into("values-in") }
    into(layout.buildDirectory.dir("generated/composeResourcesWithLegacyCodes"))
}

compose.resources {
    packageOfResClass = "com.drdisagree.teledrive.resources"
    publicResClass = true
    customDirectory(
        sourceSetName = "commonMain",
        directoryProvider = layout.dir(composeResourcesWithLegacyCodes.map { it.destinationDir })
    )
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
