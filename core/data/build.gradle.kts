plugins {
    alias(libs.plugins.android.library)
    id("slinger.android.library")
    id("slinger.android.hilt")
    id("slinger.android.room")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "in.enterweb.slinger.core.data"
}

dependencies {
    implementation(project(":core:security"))
    implementation(project(":core:sessions"))

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.bouncycastle.prov)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
