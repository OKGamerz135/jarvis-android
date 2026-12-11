package dev.jarvis.assistant.ui.components

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** D-6.5: the app bar is the shared JarvisTopBar and keeps every existing action. Source-text wiring only; it does not prove rendering. */
class AppBarWiringTest {
    private fun src(p: String): String {
        val c = listOf("app/src/main/java/dev/jarvis/assistant/", "src/main/java/dev/jarvis/assistant/")
        return c.map { File(it + p) }.first { it.exists() }.readText()
    }

    private val main get() = src("MainActivity.kt")
    private val bar get() = src("ui/components/JarvisTopBar.kt")

    @Test fun mainActivityUsesTheSharedBar() {
        assertTrue(main.contains("JarvisTopBar("))
        assertFalse("the raw Material bar is wrapped, not used directly", Regex("""\bTopAppBar\(""").containsMatchIn(main))
        assertEquals(1, Regex("""JarvisTopBar\(""").findAll(main).count())
    }

    @Test fun navigationAndActionsAreUnchanged() {
        assertTrue(main.contains("backDispatcher?.onBackPressed() ?: run { nav = nav.back() }"))
        assertTrue(main.contains("onBack = if (nav.canGoBack)"))
        assertTrue(main.contains("TextButton(onClick = { nav = nav.open(Screen.History) }) { Text(\"Chats\") }"))
        assertTrue(main.contains("chatVm.newChat()"))
        assertTrue(main.contains("contentDescription = \"New chat\""))
        assertTrue(main.contains("nav = nav.open(Screen.Settings)"))
        assertTrue(main.contains("contentDescription = \"Settings\""))
        // the actions still appear only on Home
        assertTrue(Regex("""actions = \{\s*if \(screen == Screen\.Home\)""").containsMatchIn(main))
        // the provider screen still titles itself with the provider being edited
        assertTrue(main.contains("if (screen == Screen.Provider) nav.editing?.let { registry.get(it)?.label } ?: screen.title else screen.title"))
        // the screens and insets handling are untouched
        assertTrue(main.contains("Modifier.padding(padding).consumeWindowInsets(padding)"))
    }

    @Test fun backButtonKeepsItsAccessibleName() {
        assertTrue(bar.contains("contentDescription = \"Back\""))
        assertTrue(bar.contains("if (onBack != null)"))
    }

    @Test fun barUsesOnlyThemeColoursAndTheTypeScale() {
        assertFalse(bar.contains("Color(0x"))
        assertFalse(bar.contains("RoundedCornerShape"))
        assertFalse(Regex("""\d\s*\.sp\b|fontSize\s*=""").containsMatchIn(bar))
        assertFalse(Regex("""\.height\(\d+\.dp\)""").containsMatchIn(bar))
        for (c in listOf("colors.background", "colors.onBackground", "colors.onSurfaceVariant", "colors.outlineVariant")) assertTrue(c, bar.contains(c))
        assertTrue(bar.contains("MaterialTheme.typography.titleLarge"))
    }

    @Test fun titleIsAHeadingOnOneLineThatEllipsizes() {
        assertTrue(bar.contains("heading()"))
        assertTrue(bar.contains("maxLines = 1"))
        assertTrue(bar.contains("TextOverflow.Ellipsis"))
    }

    @Test fun barStaysFlatAndKeepsTheMaterialInsets() {
        assertTrue(bar.contains("TopAppBar("))
        assertTrue(bar.contains("scrolledContainerColor = colors.background"))
        assertTrue(bar.contains("HorizontalDivider("))
    }
}
