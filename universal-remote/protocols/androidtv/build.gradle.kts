plugins {
    id("remote.jvm")
    `java-test-fixtures`
}

dependencies {
    api(project(":core:model"))
    // The fake TV is also used by the controller's tests.
    testFixturesImplementation(libs.kotlinx.coroutines.core)
}
