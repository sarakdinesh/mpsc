pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "UniversalRemote"

include(":app")
include(":core:model", ":core:database", ":core:hardware", ":core:ui")
include(":protocols:ir", ":protocols:androidtv")
include(":features:home", ":features:devices", ":features:remote", ":features:discovery", ":features:settings")
include(":tools:catalog:builder")
