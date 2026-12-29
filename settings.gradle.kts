pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = java.net.URI.create("https://jitpack.io") }
    }
}

rootProject.name = "EnterwebSlinger"

include(":app")
include(":core:designsystem")
include(":core:security")
include(":core:network")
include(":core:data")
include(":core:sessions")
include(":feature:auth")
include(":feature:pulse")
include(":feature:probe")
include(":feature:operate")
include(":feature:defend")
include(":feature:aiops")
