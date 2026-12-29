plugins {
    alias(libs.plugins.android.library)
    id("slinger.android.library")
    id("slinger.android.compose")
    id("slinger.android.hilt")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "in.enterweb.slinger.feature.operate"

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }
}

dependencies {
    implementation(project(":core:designsystem"))
    implementation(project(":core:security"))
    implementation(project(":core:network"))
    implementation(project(":core:data"))
    implementation(project(":core:sessions"))

    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    implementation(libs.sshj)
    implementation(libs.snmp4j)
    implementation(libs.unboundid.ldap.sdk)
    implementation(libs.commons.net)
    implementation(libs.smbj)
    implementation(libs.jgit)
    implementation(libs.paho.mqtt)
    implementation(libs.usb.serial.android)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.cio)
    implementation(libs.bouncycastle.prov)
    implementation(libs.bouncycastle.pkix)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.barcode.scanning)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockito.core)
}
