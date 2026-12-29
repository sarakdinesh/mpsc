plugins {
    id("remote.android.library")
    id("remote.compose")
}

dependencies {
    "implementation"(project(":core:model"))
    "implementation"(project(":core:database"))
    "implementation"(project(":core:hardware"))
    "implementation"(project(":core:ui"))
    "implementation"(project(":protocols:ir"))
}
