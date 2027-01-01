// AGP compile le Kotlin lui-même ; cette ligne fixe la version de Kotlin qu'il utilise.
buildscript {
    dependencies { classpath(libs.kotlin.gradle.plugin) }
}
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
