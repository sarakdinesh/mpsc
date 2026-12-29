plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

android {
    // :core:hardware -> com.universalremote.core.hardware
    namespace = "com.universalremote" + path.replace(':', '.')
    compileSdk = libs.int("compileSdk")
    defaultConfig { minSdk = libs.int("minSdk") }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
    lint { warningsAsErrors = false; abortOnError = true }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    "implementation"(libs.lib("hilt-android"))
    "ksp"(libs.lib("hilt-compiler"))
    "implementation"(libs.lib("kotlinx-coroutines-android"))
    "testImplementation"(libs.lib("junit"))
    "testImplementation"(libs.lib("robolectric"))
    "testImplementation"(libs.lib("androidx-test-core"))
    "testImplementation"(libs.lib("androidx-test-junit"))
    "testImplementation"(libs.lib("kotlinx-coroutines-test"))
}
