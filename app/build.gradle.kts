import com.android.build.api.dsl.ApplicationExtension
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    id("slinger.android.application")
    id("slinger.android.compose")
    id("slinger.android.hilt")
    alias(libs.plugins.kotlin.serialization)
}

configure<ApplicationExtension> {
    namespace = "in.enterweb.slinger"

    defaultConfig {
        manifestPlaceholders["appAuthRedirectScheme"] = "in.enterweb.slinger"
    }

    val keystorePropsFile = rootDir.resolve("keystore.properties")
    val keystoreProps = Properties().apply {
        if (keystorePropsFile.exists()) {
            keystorePropsFile.inputStream().use { load(it) }
        }
    }

    val storeFilePath = keystoreProps.getProperty("storeFile") ?: System.getenv("SLINGER_STORE_FILE")
    val storePass = keystoreProps.getProperty("storePassword") ?: System.getenv("SLINGER_STORE_PASSWORD")
    val aliasName = keystoreProps.getProperty("keyAlias") ?: System.getenv("SLINGER_KEY_ALIAS")
    val keyPass = keystoreProps.getProperty("keyPassword") ?: System.getenv("SLINGER_KEY_PASSWORD")

    val isSigningConfigured = !storeFilePath.isNullOrBlank() &&
            !storePass.isNullOrBlank() &&
            !aliasName.isNullOrBlank() &&
            !keyPass.isNullOrBlank() &&
            file(storeFilePath).exists()

    signingConfigs {
        if (isSigningConfigured) {
            create("release") {
                storeFile = file(storeFilePath)
                storePassword = storePass
                keyAlias = aliasName
                keyPassword = keyPass
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (isSigningConfigured) {
                signingConfig = signingConfigs.getByName("release")
            } else {
                logger.warn("WARNING: Release signing credentials not found in keystore.properties or environment. Release build will be unsigned.")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }
}

dependencies {
    implementation(project(":core:designsystem"))
    implementation(project(":core:security"))
    implementation(project(":core:network"))
    implementation(project(":core:data"))
    implementation(project(":core:sessions"))

    implementation(project(":feature:auth"))
    implementation(project(":feature:pulse"))
    implementation(project(":feature:probe"))
    implementation(project(":feature:operate"))
    implementation(project(":feature:defend"))
    implementation(project(":feature:aiops"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.biometric)

    implementation(libs.material3.adaptive)
    implementation(libs.material3.adaptive.layout)
    implementation(libs.material3.adaptive.navigation)
    implementation(libs.material3.adaptive.navigation.suite)
    implementation(libs.androidx.window)

    implementation(libs.androidx.glance)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)

    implementation(libs.bouncycastle.prov)

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.androidx.testext.junit)
    androidTestImplementation(libs.androidx.testrunner)
    androidTestImplementation(libs.androidx.uitest.junit4)
    debugImplementation(libs.androidx.uitest.manifest)
}
