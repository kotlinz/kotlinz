pluginManagement {
    repositories {
        mavenCentral {
            content {
                includeGroup("com.google.devtools.ksp")
            }
        }
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "kotlinz"
include("lens-processor", "lens-processor-test")
