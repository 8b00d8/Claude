pluginManagement {
    repositories {
        google()
        mavenCentral()
        // Google's copy of Maven Central, when Maven Central turns build machines away
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Google's copy of Maven Central, when Maven Central turns build machines away
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
    }
}
rootProject.name = "OpenDriveHome"
include(":app")
