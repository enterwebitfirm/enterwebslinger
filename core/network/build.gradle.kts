plugins {
    alias(libs.plugins.android.library)
    id("slinger.android.library")
    id("slinger.android.hilt")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "in.enterweb.slinger.core.network"

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }
}

dependencies {
    implementation(project(":core:security"))
    implementation(project(":core:sessions"))
    implementation(project(":core:data"))

    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.cio)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)

    implementation(libs.sshj)
    implementation(libs.snmp4j)
    implementation(libs.unboundid.ldap.sdk)
    implementation(libs.commons.net)
    implementation(libs.smbj)
    implementation(libs.jgit)
    implementation(libs.paho.mqtt)
    implementation(libs.usb.serial.android)
    implementation(libs.wireguard.android)
    implementation(libs.bouncycastle.prov)
    implementation(libs.bouncycastle.pkix)
    implementation(libs.grpc.protobuf)
    implementation(libs.grpc.okhttp)
    implementation(libs.grpc.stub)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockito.core)
    testImplementation(libs.robolectric)
    testImplementation("org.json:json:20240303")
}
