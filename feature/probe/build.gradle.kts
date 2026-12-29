plugins {
    alias(libs.plugins.android.library)
    id("slinger.android.library")
    id("slinger.android.compose")
    id("slinger.android.hilt")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "in.enterweb.slinger.feature.probe"
}

dependencies {
    implementation(project(":core:designsystem"))
    implementation(project(":core:security"))
    implementation(project(":core:network"))
    implementation(project(":core:data"))
    implementation(project(":core:sessions"))

    implementation(libs.okhttp)
    implementation(libs.bouncycastle.prov)
    implementation(libs.bouncycastle.pkix)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.androidx.hilt.navigation.compose)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
