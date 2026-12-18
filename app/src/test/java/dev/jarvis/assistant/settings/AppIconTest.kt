package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO

class AppIconTest {
    private val main = listOf(File("src/main"), File("app/src/main")).first { File(it, "AndroidManifest.xml").isFile }
    private val manifest get() = File(main, "AndroidManifest.xml").readText()

    @Test fun theDefaultIconIsOnWhenNothingIsSet() {
        assertEquals(AppIcon.J, AppIconModel.current(emptyMap()))
        assertEquals(AppIcon.J, AppIconModel.current(AppIcon.entries.associateWith { AliasState.Default }))
    }

    @Test fun theEnabledAliasWins() {
        val s = AppIcon.entries.associateWith { AliasState.Disabled } + (AppIcon.Halo to AliasState.Enabled)
        assertEquals(AppIcon.Halo, AppIconModel.current(s))
        val both = mapOf(AppIcon.J to AliasState.Disabled, AppIcon.Orbit to AliasState.Enabled)
        assertEquals(AppIcon.Orbit, AppIconModel.current(both))
    }

    @Test fun theChosenIconIsTurnedOnBeforeTheOthersAreTurnedOff() {
        for (icon in AppIcon.entries) {
            val plan = AppIconModel.plan(icon)
            assertEquals(icon to true, plan.first())
            assertEquals(AppIcon.entries.size, plan.size)
            assertEquals(AppIcon.entries.size - 1, plan.count { !it.second })
            assertEquals(AppIcon.entries.toSet(), plan.map { it.first }.toSet())
        }
    }

    @Test fun exactlyOneIconIsOnByDefault() {
        assertEquals(1, AppIcon.entries.count { it.defaultEnabled })
        assertTrue(AppIcon.J.defaultEnabled)
    }

    @Test fun theManifestHasOneAliasPerIconAndOnlyTheDefaultIsEnabled() {
        val aliases = Regex("""<activity-alias\b[^>]*>""").findAll(manifest).map { it.value }.toList()
        assertEquals(AppIcon.entries.size, aliases.size)
        for (icon in AppIcon.entries) {
            val a = aliases.single { it.contains("android:name=\".${icon.aliasName}\"") }
            assertTrue(a.contains("android:targetActivity=\".MainActivity\""))
            assertEquals(icon.aliasName, icon.defaultEnabled, a.contains("android:enabled=\"true\""))
            assertEquals(icon.aliasName, !icon.defaultEnabled, a.contains("android:enabled=\"false\""))
        }
        // The launcher entry lives on the aliases only, one each; the activity has none.
        assertEquals(AppIcon.entries.size, Regex("android.intent.category.LAUNCHER").findAll(manifest).count())
        val activity = Regex("""<activity\b[^>]*android:name="\.MainActivity"[^>]*>""").find(manifest)!!.value
        assertTrue("the activity tag is self-closing, so it has no intent filter", activity.trimEnd().endsWith("/>"))
    }

    @Test fun noNewPermissionOrComponentWasAdded() {
        val perms = Regex("""<uses-permission android:name="([^"]+)"""").findAll(manifest).map { it.groupValues[1] }.toSet()
        assertEquals(
            setOf("android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE", "android.permission.REQUEST_INSTALL_PACKAGES"),
            perms,
        )
        assertEquals(1, Regex("""<receiver\b""").findAll(manifest).count())
    }

    @Test fun everyIconHasItsAdaptiveFileAndAPictureOf512Pixels() {
        for ((icon, name) in listOf(AppIcon.J to "j", AppIcon.Orbit to "orbit", AppIcon.Halo to "halo", AppIcon.Facet to "facet")) {
            val xml = File(main, "res/mipmap-anydpi/" + (if (icon == AppIcon.J) "ic_launcher" else "ic_launcher_$name") + ".xml").readText()
            assertTrue(xml.contains("@drawable/icon_$name"))
            val png = File(main, "res/drawable-nodpi/icon_$name.png")
            assertTrue(png.isFile)
            val img = ImageIO.read(png)
            assertEquals(512, img.width); assertEquals(512, img.height)
            // The supplied pictures had a solid white strip on an edge; it was removed. Each outer line must now be dark on average.
            fun lum(x: Int, y: Int): Int { val px = img.getRGB(x, y); return (((px shr 16) and 255) + ((px shr 8) and 255) + (px and 255)) / 3 }
            for (e in intArrayOf(0, 1, 2, 509, 510, 511)) {
                val column = (0 until 512).map { lum(e, it) }.average()
                val row = (0 until 512).map { lum(it, e) }.average()
                assertTrue("$name column $e = $column", column < 80)
                assertTrue("$name row $e = $row", row < 80)
            }
        }
    }

    @Test fun theSettingsCardUsesOnlyTheSwitchAndStoresNothing() {
        val card = File(main, "java/dev/jarvis/assistant/ui/settings/AppIconCard.kt").readText()
        for (bad in listOf("DataStore", "SettingsRepository", "SharedPreferences", "READ_", "WRITE_")) assertFalse(bad, card.contains(bad))
        assertTrue(card.contains("PackageManager.DONT_KILL_APP"))
        assertTrue(card.contains("AppIconModel.plan(icon)"))
        assertTrue(File(main, "java/dev/jarvis/assistant/ui/settings/SettingsScreens.kt").readText().contains("HubEntry.AppIcon -> AppIconCard()"))
    }
}
