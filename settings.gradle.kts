pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "KitsuGram"

include(":shared")
include(":core")
include(":ui")
include(":plugins")
include(":androidApp")
include(":desktopApp")
