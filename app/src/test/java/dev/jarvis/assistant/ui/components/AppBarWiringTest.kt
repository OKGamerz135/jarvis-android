package dev.jarvis.assistant.ui.components

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** D-6.5R: the app bar is the shared JarvisTopBar ("core bar") and keeps every existing action. Source-text wiring only; it does not prove rendering. */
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
        assertTrue("Chats keeps its name when collapsed to an icon", main.contains("contentDescription = \"Chats\""))
        assertTrue(main.contains("if (compactActions())"))
        assertTrue(main.contains("chatVm.newChat()"))
        assertTrue(main.contains("contentDescription = \"New chat\""))
        assertTrue(main.contains("nav = nav.open(Screen.Settings)"))
        assertTrue(main.contains("contentDescription = \"Settings\""))
        // Owner request 19 Dec: Home has no bar. The same three actions float in the same pill over the Home chat; every other screen keeps the bar.
        assertTrue(main.contains("if (screen != Screen.Home) JarvisTopBar("))
        assertTrue(main.contains("ActionPill {"))
        assertTrue("the pill is composed inside the Home branch", main.indexOf("Screen.Home -> Box(modifier)") < main.indexOf("ActionPill {"))
        assertTrue(Regex("""actions = null,\s*\)\s*\},\s*\) \{ padding ->""").containsMatchIn(main))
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
        assertFalse(Regex("""fontSize\s*=""").containsMatchIn(bar))
        for (c in listOf("colors.surfaceContainer", "colors.surfaceContainerHighest", "colors.onSurface"))
            assertTrue(c, bar.contains(c) || bar.contains(c.replace("colors.", "MaterialTheme.colorScheme.")))
        assertTrue(bar.contains("MaterialTheme.typography.titleLarge"))
    }

    @Test fun titleIsAHeadingOnOneLineThatEllipsizes() {
        assertTrue(bar.contains("heading()"))
        assertTrue(bar.contains("maxLines = 1"))
        assertTrue(bar.contains("TextOverflow.Ellipsis"))
    }

    @Test fun designIsAShapeNotADividerOrAFlatBar() {
        assertFalse("no divider", bar.contains("HorizontalDivider"))
        assertFalse("no raw Material bar", Regex("""\bTopAppBar\(""").containsMatchIn(bar))
        assertTrue(bar.contains("RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)"))
        assertTrue(bar.contains("color = colors.surfaceContainer"))
    }

    @Test fun largeTextAndInsetsAreHandled() {
        assertTrue("the bar grows, it never clips", bar.contains("heightIn(min = 64.dp)"))
        assertFalse(Regex("""\.height\(\d+\.dp\)""").containsMatchIn(bar))
        assertTrue(bar.contains("statusBarsPadding()"))
        assertTrue(bar.contains("fontScale > 1.25f"))
        assertTrue(bar.contains("screenWidthDp < 360"))
    }

    @Test fun noLogoOrMarkAnywhereInTheBar() {
        for (banned in listOf("CoreMark", "Canvas", "drawCircle", "drawArc", "Image(", "painterResource", "ImageVector", "R.drawable", "R.mipmap"))
            assertFalse("the bar must not draw or load a logo: $banned", bar.contains(banned))
        assertFalse(main.contains("CoreMark"))
    }

    @Test fun homeIsTheWordmarkAloneAndOtherScreensHaveBack() {
        assertTrue(bar.contains("letterSpacing = if (isHome)"))
        assertTrue(bar.contains("fontWeight = if (isHome) FontWeight.Bold"))
        assertTrue("wordmark sits on the content edge when there is no Back button", bar.contains("padding(start = if (onBack == null) 4.dp else 0.dp)"))
        assertTrue("actions are one pill, composed only when passed", bar.contains("if (actions != null) ActionPill(actions)"))
        assertTrue(bar.contains("CircleShape"))
        assertTrue(bar.contains("contentDescription = \"Back\""))
    }

    @Test fun backAndActionTargetsKeepTheDefaultMinimumSize() {
        // IconButton is 48dp; nothing in the bar shrinks it.
        assertFalse(Regex("""IconButton\([^)]*size\(""").containsMatchIn(bar))
    }
}
