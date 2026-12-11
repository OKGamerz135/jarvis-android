pluginManagement {
    repositories {
        google()
        mavenCentral()
        // Same bytes as Maven Central, so the pinned checksums in gradle/verification-metadata.xml still apply. It is only
        // a fallback for when Central does not answer for an artifact.
        maven {
            name = "centralMirror"
            url = uri("https://maven-central.storage-download.googleapis.com/maven2")
        }
        // The Plugin Portal hosts a DIFFERENT marker POM from Central for the Kotlin plugins (679 vs 1411 bytes for
        // org.jetbrains.kotlin.android 2.2.0). If Gradle ever fell through to it, dependency verification would fail
        // with "Dependency verification failed ... from repository Gradle Central Plugin Repository". Never let it
        // serve Kotlin groups. Verification stays fully on.
        gradlePluginPortal {
            content { excludeGroupByRegex("org\\.jetbrains\\.kotlin(\\..*)?") }
        }
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "jarvis-android"
include(":app")
