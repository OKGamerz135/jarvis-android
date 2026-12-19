package dev.jarvis.assistant.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Layer 1: reads Kotlin source as text. It proves the shared components exist, are adopted where D-3b says, and that
 * the provider screens were left alone. It does not compile Compose, render anything, or prove how it looks.
 */
class ComponentsWiringTest {
    private fun main(): File =
        listOf(File("src/main/java/dev/jarvis/assistant"), File("app/src/main/java/dev/jarvis/assistant"))
            .firstOrNull { it.isDirectory } ?: throw AssertionError("cannot find app sources from ${File(".").absoluteFile}")

    private fun src(rel: String): String {
        val f = File(main(), rel)
        if (!f.isFile) throw AssertionError("missing file: ${f.path}")
        return f.readText()
    }

    private val components = listOf(
        "ScreenContainer", "JarvisCard", "SectionHeader", "NavCard", "ChipGroup",
        "EmptyState", "LoadingState", "Notice",
    )
    private val unconsumed = listOf("SelectRow")
    // SelectRow lost its only consumer when the Personality card was removed (owner request, 19 Dec).
    // The component file and its accessibility pins are kept; it just has no consumer pin until reused.
    private val adopters = listOf(
        "ui/settings/SettingsScreens.kt", "ui/settings/AppearanceStudioScreen.kt",
        "ui/settings/MemoryScreen.kt", "ui/settings/DiagnosticsScreen.kt",
    )

    @Test fun everyComponentFileExistsAndDeclaresItsComposable() {
        for (c in components + unconsumed) assertTrue("$c", Regex("""fun\s+(<[^>]*>\s*)?$c\s*[<(]""").containsMatchIn(src("ui/components/$c.kt")))
    }

    @Test fun everyComponentHasARealConsumerOutsideTheComponentsPackage() {
        val consumers = adopters.joinToString("\n") { src(it) }
        for (c in components) assertTrue("$c has no consumer", Regex("""\b$c\s*[(<]""").containsMatchIn(consumers))
    }

    @Test fun componentsUseNoHexColoursOrShapeLiterals() {
        for (c in components) {
            val t = src("ui/components/$c.kt")
            assertTrue("$c hex", !Regex("""Color\(0x""").containsMatchIn(t))
            assertTrue("$c shape", !t.contains("RoundedCornerShape"))
        }
    }

    @Test fun adoptedScreensUseScreenContainerNotScreenColumn() {
        for (f in listOf("ui/settings/MemoryScreen.kt", "ui/settings/DiagnosticsScreen.kt")) {
            val t = src(f)
            assertTrue("$f ScreenContainer", t.contains("ScreenContainer("))
            assertTrue("$f ScreenColumn", !t.contains("ScreenColumn("))
        }
        val hub = src("ui/settings/SettingsScreens.kt")
        assertTrue(hub.contains("ScreenContainer("))
    }

    @Test fun providerHelpersAndProviderFilesAreUntouched() {
        val hub = src("ui/settings/SettingsScreens.kt")
        assertTrue(Regex("""fun\s+ScreenColumn\(""").containsMatchIn(hub))
        assertTrue(Regex("""fun\s+Loading\(""").containsMatchIn(hub))
        assertTrue(Regex("""fun\s+SectionTitle\(""").containsMatchIn(hub))
        val providerRegion = hub.substring(hub.indexOf("fun ProviderScreen"))
        assertTrue("provider region still uses ScreenColumn", providerRegion.contains("ScreenColumn("))
        for (f in listOf("ui/settings/ProvidersScreen.kt", "ui/settings/ProviderTools.kt")) {
            val t = src(f)
            assertTrue("$f must not import ui.components", !t.contains("assistant.ui.components"))
        }
    }

    @Test fun accessibilityContractsArePresent() {
        assertTrue(src("ui/components/SelectRow.kt").contains("heightIn(min = 48.dp)"))
        assertTrue(src("ui/components/SelectRow.kt").contains("Role.RadioButton"))
        assertTrue(src("ui/components/ChipGroup.kt").contains("selectableGroup()"))
        assertTrue(src("ui/components/Notice.kt").contains("LiveRegionMode.Polite"))
        assertTrue(src("ui/components/SectionHeader.kt").contains("heading()"))
        assertTrue(src("ui/components/LoadingState.kt").contains("\"Loading\""))
    }

    @Test fun noNewPrivateDuplicatesRemainInAdoptedScreens() {
        val hub = src("ui/settings/SettingsScreens.kt")
        assertEquals(0, Regex("""private fun NavCard\(""").findAll(hub).count())
        assertEquals(0, Regex("""private fun RadioRow\(""").findAll(hub).count())
    }
}
