buildscript {
    dependencies {
        // AGP 9 has built-in Kotlin, but the default KGP is older than the
        // stdlib that kotlinx-coroutines resolves. Pin a matching compiler so
        // Kotlin sources and the coroutine runtime agree on metadata.
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
}
