plugins {
    alias(libs.plugins.android.library)
    id("slinger.android.library")
    id("slinger.android.compose")
    id("slinger.android.hilt")
}

android {
    namespace = "in.enterweb.slinger.core.designsystem"
}

dependencies {
    implementation(project(":core:security"))
    implementation(project(":core:sessions"))
    implementation(project(":core:network"))
    implementation(project(":core:data"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.material3.adaptive)
    implementation(libs.material3.adaptive.layout)
    implementation(libs.material3.adaptive.navigation)
    implementation(libs.material3.adaptive.navigation.suite)
}
