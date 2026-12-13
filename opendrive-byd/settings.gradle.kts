pluginManagement {
    repositories {
        google()
        // Google's mirror of Maven Central first: Maven Central itself turns build machines away when busy (HTTP 429)
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Google's mirror of Maven Central first: Maven Central itself turns build machines away when busy (HTTP 429)
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}
rootProject.name = "OpenDriveBYD"
include(":app")
