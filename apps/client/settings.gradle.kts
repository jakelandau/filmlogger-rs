pluginManagement {
    repositories {
        google()
        // Maven Central rate-limits shared cloud egress IPs (GitHub runners) with
        // HTTP 429, and Gradle does not retry 429s. Google's official Central
        // mirror is listed in Maven Central's own repository metadata; keep
        // mavenCentral() as the fallback for artifacts the mirror has not
        // ingested yet (it can lag by a day).
        maven("https://maven-central.storage-download.googleapis.com/maven2/") {
            name = "MavenCentralMirror"
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/") {
            name = "MavenCentralMirror"
        }
        mavenCentral()
    }
}

rootProject.name = "FilmLoggerClient"

include(":shared")
include(":androidApp")
include(":desktopApp")
