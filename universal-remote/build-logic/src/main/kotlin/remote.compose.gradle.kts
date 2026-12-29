import com.android.build.api.dsl.CommonExtension

plugins { id("org.jetbrains.kotlin.plugin.compose") }

(extensions.getByName("android") as CommonExtension<*, *, *, *, *, *>).buildFeatures.compose = true

dependencies {
    "implementation"(platform(libs.lib("compose-bom")))
    "implementation"(libs.lib("compose-ui"))
    "implementation"(libs.lib("compose-material3"))
    "implementation"(libs.lib("compose-material-icons"))
    "implementation"(libs.lib("compose-ui-tooling-preview"))
    "debugImplementation"(libs.lib("compose-ui-tooling"))
    "implementation"(libs.lib("androidx-lifecycle-runtime-compose"))
    "implementation"(libs.lib("androidx-lifecycle-viewmodel-compose"))
    "implementation"(libs.lib("hilt-navigation-compose"))
}
