pluginManagement {
    repositories {
        google()
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2") }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2") }
        mavenCentral()
    }
}

rootProject.name = "quran-audio-mushaf"

include(
    ":core:core-model",
    ":core:core-text",
    ":core:core-database",
    ":core:core-alignment",
    ":core:core-audio",
    ":designsystem",
    ":feature:feature-mushaf",
    ":androidApp",
    ":desktopApp",
)
