pluginManagement {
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
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.10.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}

rootProject.name = "My Application"
include(":app")
include(":baselineprofile")
include(":ffmpeg-decoder-downmix")
// YouTube engine (SmartTube's MediaServiceCore, MIT), vendored with NuvioPlusIPTV's three patches.
include(":mediaservicecore")
for (component in listOf("mediaserviceinterfaces", "youtubeapi", "sharedutils", "commons-io-2.8.0", "j2v8")) {
    include(":mediaservicecore:$component")
}
