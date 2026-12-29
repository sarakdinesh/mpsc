plugins {
    id("remote.android.library")
    alias(libs.plugins.room)
}

room { schemaDirectory("$projectDir/schemas") }

android {
    // Room's exported schemas are used by the migration tests and by the catalog builder.
    sourceSets.getByName("test").assets.srcDir("$projectDir/schemas")
}

dependencies {
    api(project(":core:model"))
    api(project(":protocols:ir"))
    api(project(":protocols:androidtv"))
    api(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.androidx.datastore)
    ksp(libs.room.compiler)
    testImplementation(libs.room.testing)
    testImplementation(libs.turbine)
}
