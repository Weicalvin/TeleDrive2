// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.compose.multiplatform) apply false
}
// Temporary CI diagnostic: surface failure causes as annotations (logs need login).
gradle.buildFinished {
    var c: Throwable? = failure
    while (c != null) {
        println("::error title=BUILDFAIL::" + (c.message ?: c.toString()).replace("\n", " | ").take(900))
        c = c.cause
    }
}
