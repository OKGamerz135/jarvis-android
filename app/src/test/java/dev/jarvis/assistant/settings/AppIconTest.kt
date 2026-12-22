package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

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

    @Test fun everyIconHasItsAdaptiveFileAndA512PixelPicture() {
        for ((icon, name) in listOf(AppIcon.J to "j", AppIcon.Orbit to "orbit", AppIcon.Halo to "halo", AppIcon.Facet to "facet", AppIcon.Streak to "streak", AppIcon.Loop to "loop", AppIcon.Node to "node")) {
            val xml = File(main, "res/mipmap-anydpi/" + (if (icon == AppIcon.J) "ic_launcher" else "ic_launcher_$name") + ".xml").readText()
            assertTrue(xml.contains("@drawable/icon_$name"))
            val png = File(main, "res/drawable-nodpi/icon_$name.png")
            assertTrue(png.isFile)
            // A PNG starts with 8 signature bytes, then the IHDR chunk: width and height are the big-endian ints at bytes 16 and 20.
            // (Pixel checks need javax.imageio, which Android's unit-test classpath does not have; the edge cleanup was checked by script.)
            val head = png.inputStream().use { it.readNBytes(24) }
            fun int(at: Int) = ((head[at].toInt() and 255) shl 24) or ((head[at + 1].toInt() and 255) shl 16) or ((head[at + 2].toInt() and 255) shl 8) or (head[at + 3].toInt() and 255)
            assertEquals(0x89, head[0].toInt() and 255)
            assertEquals("PNG", String(head, 1, 3, Charsets.US_ASCII))
            assertEquals(512, int(16)); assertEquals(512, int(20))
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

class CustomIconTest {
    @Test fun theRestrictionNoteIsAlwaysShownUnderTheCustomIconButton() {
        assertTrue(CustomIconModel.RESTRICTION_NOTE.contains("Android restrictions"))
        val card = java.io.File("src/main/java/dev/jarvis/assistant/ui/settings/AppIconCard.kt").readText()
        val button = card.indexOf("Add custom icon to home screen")
        assertTrue(button > 0 && card.indexOf("CustomIconModel.RESTRICTION_NOTE", button) > button)
    }

    private val main = listOf(File("src/main"), File("app/src/main")).first { File(it, "AndroidManifest.xml").isFile }
    private fun src(rel: String) = File(main, "java/dev/jarvis/assistant/$rel").readText()

    @Test fun cropIsTheLargestCentredSquareAndNeverStretches() {
        assertEquals(CustomIconModel.Crop(0, 0, 100), CustomIconModel.centerCrop(100, 100))
        assertEquals(CustomIconModel.Crop(150, 0, 600), CustomIconModel.centerCrop(900, 600))
        assertEquals(CustomIconModel.Crop(0, 200, 400), CustomIconModel.centerCrop(400, 800))
    }

    @Test fun decodeSizeOnlyShrinksAndKeepsTheShape() {
        assertEquals(800 to 600, CustomIconModel.decodeSize(800, 600))
        assertEquals(1024 to 512, CustomIconModel.decodeSize(4096, 2048))
        assertEquals(512 to 1024, CustomIconModel.decodeSize(2000, 4000))
        val (w, h) = CustomIconModel.decodeSize(100000, 1)
        assertEquals(1024, w); assertEquals(1, h)
    }

    @Test fun theVisiblePartIsTwoThirdsOfTheLayerAndCentred() {
        assertEquals(432, CustomIconModel.LAYER_PX)
        assertEquals(288, CustomIconModel.VISIBLE_PX)
        assertEquals(72, CustomIconModel.INSET_PX)
        assertEquals(CustomIconModel.LAYER_PX, CustomIconModel.INSET_PX * 2 + CustomIconModel.VISIBLE_PX)
    }

    @Test fun itUsesThePickerAndTheShortcutServiceOnlyAndKeepsNothing() {
        val shortcut = src("ui/settings/CustomIconShortcut.kt")
        val card = src("ui/settings/AppIconCard.kt")
        assertTrue(card.contains("ActivityResultContracts.PickVisualMedia()"))
        assertTrue(shortcut.contains("requestPinShortcut("))
        assertTrue(shortcut.contains("Icon.createWithAdaptiveBitmap("))
        assertTrue(shortcut.contains("isRequestPinShortcutSupported"))
        for (bad in listOf("openOutputStream", "FileOutputStream", "writeBytes", "filesDir", "DataStore", "SharedPreferences", "compress(")) assertFalse(bad, shortcut.contains(bad))
        val manifest = File(main, "AndroidManifest.xml").readText()
        assertFalse(manifest.contains("READ_MEDIA") || manifest.contains("READ_EXTERNAL") || manifest.contains("WRITE_EXTERNAL") || manifest.contains("INSTALL_SHORTCUT"))
    }

    @Test fun theOriginalIconIsLeftAloneAndSaidSo() {
        assertTrue(CustomIconModel.ASKED.contains("original JARVIS icon stays"))
    }
}
