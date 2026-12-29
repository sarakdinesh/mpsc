plugins { id("remote.android.library") }

dependencies {
    api(project(":core:model"))
    api(project(":protocols:ir"))
    implementation(project(":core:database"))
    implementation(libs.androidx.core)
}
