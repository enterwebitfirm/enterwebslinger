plugins {
    `kotlin-dsl`
}

group = "in.enterweb.slinger.buildlogic"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

dependencies {
    compileOnly(libs.findLibrary("android-gradlePlugin").get())
    compileOnly(libs.findLibrary("kotlin-gradlePlugin").get())
    compileOnly(libs.findLibrary("ksp-gradlePlugin").get())
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "slinger.android.application"
            implementationClass = "in.enterweb.slinger.buildlogic.AndroidApplicationConventionPlugin"
        }
        register("androidLibrary") {
            id = "slinger.android.library"
            implementationClass = "in.enterweb.slinger.buildlogic.AndroidLibraryConventionPlugin"
        }
        register("androidCompose") {
            id = "slinger.android.compose"
            implementationClass = "in.enterweb.slinger.buildlogic.AndroidComposeConventionPlugin"
        }
        register("androidHilt") {
            id = "slinger.android.hilt"
            implementationClass = "in.enterweb.slinger.buildlogic.AndroidHiltConventionPlugin"
        }
        register("androidRoom") {
            id = "slinger.android.room"
            implementationClass = "in.enterweb.slinger.buildlogic.AndroidRoomConventionPlugin"
        }
    }
}
