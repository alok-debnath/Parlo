pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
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
        // Only for spake2-android, the SPAKE2 key exchange of wireless-debugging pairing.
        exclusiveContent {
            forRepository { maven("https://jitpack.io") }
            filter { includeGroup("com.github.MuntashirAkon.spake2-java") }
        }
    }
}

rootProject.name = "Parlo"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

include(":app")

include(":core:model")
include(":core:designsystem")
include(":core:database")
include(":core:data")
include(":core:telecom")
include(":core:adb")
include(":core:recorder")
include(":core:recording")
include(":core:updater")
include(":core:mms")
include(":core:messaging")

include(":feature:dialer")
include(":feature:recents")
include(":feature:contacts")
include(":feature:recordings")
include(":feature:settings")
include(":feature:incall")
include(":feature:recorder")
include(":feature:search")
include(":feature:onboarding")
include(":feature:messages")

include(":recorder:daemon")
