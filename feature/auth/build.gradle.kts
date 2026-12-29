plugins {
    alias(libs.plugins.android.library)
    id("slinger.android.library")
    id("slinger.android.compose")
    id("slinger.android.hilt")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "in.enterweb.slinger.feature.auth"

    defaultConfig {
        manifestPlaceholders["appAuthRedirectScheme"] = "in.enterweb.slinger"
    }
}

dependencies {
    implementation(project(":core:designsystem"))
    implementation(project(":core:security"))
    implementation(project(":core:sessions"))

    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.appauth)
}
