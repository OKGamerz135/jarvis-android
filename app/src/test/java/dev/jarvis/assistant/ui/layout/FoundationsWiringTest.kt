package dev.jarvis.assistant.ui.layout

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Layer 1: source-text checks. They show the files say what they should; they do not prove behaviour on a device. */
class FoundationsWiringTest {
    private fun src(rel: String): String {
        val root = listOf(File("src/main"), File("app/src/main")).firstOrNull { File(it, "java/dev/jarvis/assistant/ui/layout/ResponsiveLayout.kt").isFile }
            ?: throw AssertionError("cannot find src/main from ${File(".").absoluteFile}")
        val f = File(root, "java/dev/jarvis/assistant/$rel")
        if (!f.isFile) throw AssertionError("missing file: ${f.path}")
        return f.readText()
    }

    @Test fun pureFilesImportNothingFromAndroidOrCompose() {
        for (p in listOf("ui/layout/ResponsiveLayout.kt", "ui/theme/ReducedMotionPolicy.kt")) {
            val imports = src(p).lines().filter { it.startsWith("import ") }
            assertTrue("$p must stay pure, found $imports", imports.none { it.startsWith("import android.") || it.startsWith("import androidx.") })
        }
    }

    @Test fun composeBridgesReadTheRightPlatformValues() {
        assertTrue(src("ui/layout/LayoutCompose.kt").contains("LocalConfiguration.current.screenWidthDp"))
        val rm = src("ui/theme/ReducedMotion.kt")
        assertTrue(rm.contains("Settings.Global.ANIMATOR_DURATION_SCALE"))
        assertTrue(rm.contains("ReducedMotionPolicy.isReduced("))
        assertTrue("the observer must be removed again", rm.contains("unregisterContentObserver(observer)"))
    }

    @Test fun foundationsDoNotTouchProviderCode() {
        for (p in listOf("ui/layout/ResponsiveLayout.kt", "ui/layout/LayoutCompose.kt", "ui/theme/ReducedMotion.kt", "ui/theme/ReducedMotionPolicy.kt"))
            for (word in listOf("dev.jarvis.assistant.providers", "AiProvider", "ProviderId", "ProviderRegistry", "dev.jarvis.assistant.net", "dev.jarvis.assistant.ai"))
                assertFalse("$p must not use $word", src(p).contains(word))
    }
}
