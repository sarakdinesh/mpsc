plugins {
    id("remote.jvm")
    alias(libs.plugins.kotlin.serialization)
    application
}

application { mainClass.set("com.universalremote.tools.catalog.MainKt") }

dependencies {
    implementation(project(":core:model"))
    implementation(project(":protocols:ir"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.sqlite.jdbc)
}

tasks.named<JavaExec>("run") { workingDir = rootDir }
