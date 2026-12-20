// Plugins are declared here once, with their versions, and applied in the modules that use them.
// Declaring the Kotlin plugins with a version aligns the Kotlin Gradle plugin that AGP's built-in
// Kotlin support uses to the same version.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.room) apply false
}
