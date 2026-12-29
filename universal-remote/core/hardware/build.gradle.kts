plugins { id("remote.android.library") }

dependencies {
    api(project(":core:model"))
    api(project(":protocols:ir"))
    api(project(":protocols:androidtv"))
    implementation(project(":core:database"))
    implementation(libs.androidx.core)
    testImplementation(testFixtures(project(":protocols:androidtv")))
}
