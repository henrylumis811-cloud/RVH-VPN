pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Google-hosted mirror of Maven Central helps CI recover from Central rate limits.
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2") }
        // Alternate canonical Maven Central endpoint before the primary hostname.
        maven { url = uri("https://repo1.maven.org/maven2") }
        mavenCentral()
    }
}
rootProject.name = "RVH-VPN"
include(":app")
