package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Layer 1, source text. D-5a is model, rules and arithmetic only. These checks show the new files import nothing from Android,
 * Compose or Material, and that nothing in the app uses them yet, so D-5a cannot change what the app shows or stores.
 */
class ThemePurityTest {
    private val root = listOf(File("src/main/java/dev/jarvis/assistant"), File("app/src/main/java/dev/jarvis/assistant")).first { it.isDirectory }

    private val newFiles = listOf(
        "settings/ThemeSpec.kt", "settings/ThemeNames.kt", "settings/ThemeCodec.kt", "settings/ThemeLibrary.kt",
        "ui/theme/ThemeDeriver.kt", "ui/theme/ContrastAudit.kt", "ui/theme/ThemePresets.kt",
    )

    @Test fun newFilesImportNothingFromAndroidComposeOrMaterial() {
        for (f in newFiles) {
            val imports = File(root, f).readLines().filter { it.startsWith("import ") }
            for (i in imports) {
                assertTrue("$f: $i", !i.startsWith("import android.") && !i.startsWith("import androidx."))
            }
        }
    }

    @Test fun newFilesDoNotTouchStorageOrTheNetwork() {
        for (f in newFiles) {
            val t = File(root, f).readText()
            for (banned in listOf("DataStore", "SharedPreferences", "OkHttp", "java.net.", "java.io.File", "runBlocking")) {
                assertTrue("$f uses $banned", !t.contains(banned))
            }
        }
    }

    @Test fun nothingOutsideTheNewFilesUsesThemAndNoScreenIsWired() {
        val users = root.walkTopDown().filter { it.extension == "kt" }
            .filter { f -> val t = f.readText(); listOf("ThemeSpec", "ThemeDeriver", "ContrastAudit", "ThemeLibrary", "ThemeCodec", "ChatPalette").any { t.contains(it) } }
            .map { it.relativeTo(root).path.replace(File.separatorChar, '/') }
            .toSet()
        assertTrue(users.isNotEmpty())
        assertTrue("used outside the new files: ${users - newFiles.toSet()}", newFiles.toSet().containsAll(users))
    }

    @Test fun providerSettingsFilesAreNotReferencedByTheNewCode() {
        for (f in newFiles) {
            val t = File(root, f).readText()
            for (banned in listOf("SettingsRepository", "JarvisSettings", "SecureKeyStore", "ProviderId", "AiProvider")) assertTrue("$f mentions $banned", !t.contains(banned))
        }
    }
}
