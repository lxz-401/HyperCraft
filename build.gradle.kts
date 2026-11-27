plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    // Keep Kotlin 2.4.10 on the built-in Kotlin classpath for EzHookTool 1.3.0.
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.lsparanoid) apply false
    alias(libs.plugins.detekt) apply false
}

// Detekt 1.23.x only understands JVM targets up to 21, while the project
// compiles with a Java 25 toolchain. Detekt only parses sources, so pointing
// it at the newest target it supports is safe and keeps `detekt` runnable.
subprojects {
    plugins.withId("io.gitlab.arturbosch.detekt") {
        tasks.withType<io.gitlab.arturbosch.detekt.Detekt>().configureEach {
            jvmTarget = "21"
        }
        tasks.withType<io.gitlab.arturbosch.detekt.DetektCreateBaselineTask>().configureEach {
            jvmTarget = "21"
        }
    }
}
