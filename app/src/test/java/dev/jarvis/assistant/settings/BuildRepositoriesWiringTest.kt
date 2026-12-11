package dev.jarvis.assistant.settings

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the repository setup that stops the intermittent "Dependency verification failed" on the Kotlin plugin marker POM.
 * Source-text checks only: they prove the configuration is in place, not that Gradle behaves (CI fault-injection does that).
 */
class BuildRepositoriesWiringTest {
    private fun root(p: String): String =
        listOf("", "../", "../../").map { File(it + p) }.first { it.exists() }.readText()

    private val settings get() = root("settings.gradle.kts")
    private val pluginMgmt get() = settings.substringAfter("pluginManagement {").substringBefore("dependencyResolutionManagement")

    @Test fun centralStaysFirstThenMirrorThenRestrictedPortal() {
        val b = pluginMgmt
        val g = b.indexOf("google()")
        val c = b.indexOf("mavenCentral()")
        val m = b.indexOf("centralMirror")
        val p = b.indexOf("gradlePluginPortal")
        assertTrue(g in 0 until c)
        assertTrue(c < m)
        assertTrue(m < p)
        assertTrue(b.contains("maven-central.storage-download.googleapis.com/maven2"))
    }

    @Test fun portalCannotServeKotlinGroups() {
        val portal = pluginMgmt.substringAfter("gradlePluginPortal")
        assertTrue(portal.contains("excludeGroupByRegex"))
        assertTrue(portal.contains("org\\\\.jetbrains\\\\.kotlin"))
        // no bare, unrestricted portal declaration remains
        assertFalse(Regex("""gradlePluginPortal\(\)""").containsMatchIn(settings))
    }

    @Test fun projectDependencyRepositoriesAreUnchanged() {
        val d = settings.substringAfter("dependencyResolutionManagement")
        assertTrue(d.contains("FAIL_ON_PROJECT_REPOS"))
        assertFalse(d.contains("centralMirror"))
        assertFalse(d.contains("gradlePluginPortal"))
    }

    @Test fun dependencyVerificationIsStillFullyOnAndThePinIsUntouched() {
        val v = root("gradle/verification-metadata.xml")
        assertTrue(v.contains("<verify-metadata>true</verify-metadata>"))
        assertEquals(0, Regex("""also-trust|<trusted-artifacts>|<ignored-keys>""").findAll(v).count())
        assertEquals(
            "the Kotlin Android marker POM pin is the Maven Central bytes",
            1, Regex("""4f9349653209041b59eae0e4dc5523f884b42abebfe33cd94c1576fbd0da594f""").findAll(v).count(),
        )
        // the Portal's different POM is NOT trusted
        assertFalse(v.contains("fcf8d6aab9825287f834bc3616d034f3edfa9b8cb1ae122bee939970fb389fc6"))
        assertFalse(root("gradle.properties").contains("dependency-verification"))
    }
}
