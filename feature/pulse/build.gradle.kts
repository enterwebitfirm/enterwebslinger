plugins {
    alias(libs.plugins.android.library)
    id("slinger.android.library")
    id("slinger.android.compose")
    id("slinger.android.hilt")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "in.enterweb.slinger.feature.pulse"
}

dependencies {
    implementation(project(":core:designsystem"))
    implementation(project(":core:security"))
    implementation(project(":core:network"))
    implementation(project(":core:data"))
    implementation(project(":core:sessions"))

    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.okhttp)
    implementation(libs.snmp4j)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}
