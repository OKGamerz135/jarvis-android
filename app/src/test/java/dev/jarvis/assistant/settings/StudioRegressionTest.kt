package dev.jarvis.assistant.settings

import dev.jarvis.assistant.ui.theme.ThemePresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** D-5h. End-to-end properties of the pure pieces behind the Studio. They do not prove what the screens look like. */
class StudioRegressionTest {
    private val bg = ColorPair(0xFF060B1A.toInt(), 0xFFF4F8FC.toInt())

    @Test fun everyBuiltInThemeCanBeCopiedAndTheCopyCanBeSavedUnchanged() {
        for (p in ThemePresets.all) {
            val source = ThemePresets.specFor(p.id, bg)!!
            val saved = ThemeLibrary.apply(null, ThemeOp.Duplicate(source)) { "copy-${p.id}" } as ThemeOpResult.Saved
            val copy = saved.affected!!
            assertTrue("${p.name} copy must be savable as it is", EditorModel.report(copy).canSave)
            val again = ThemeLibrary.apply(saved.raw, ThemeOp.Update(copy)) { "x" }
            assertTrue("${p.name} copy must pass the library's own save rules", again is ThemeOpResult.Saved)
        }
    }

    @Test fun theLimitStopsTheThirteenthCopyAndNothingIsWritten() {
        var raw: String? = null
        var n = 0
        repeat(ThemeLibrary.MAX_THEMES) {
            raw = (ThemeLibrary.apply(raw, ThemeOp.Duplicate(ThemeFixtures.aurora)) { "id-${++n}" } as ThemeOpResult.Saved).raw
        }
        val refused = ThemeLibrary.apply(raw, ThemeOp.Duplicate(ThemeFixtures.aurora)) { "id-13" }
        assertEquals(ThemeOpResult.Refused(ThemeRefusal.LimitReached), refused)
    }

    @Test fun deletingTheActiveThemeFallsBackToJarvisInTheGallery() {
        val saved = ThemeLibrary.apply(null, ThemeOp.Duplicate(ThemeFixtures.ember)) { "mine" } as ThemeOpResult.Saved
        val before = ThemeState("custom:mine", saved.themes, LibraryStatus.Ok, 0, AppearanceLoadStatus.Loaded)
        assertEquals("Ember copy", StudioModel.gallery(before).single { it.inUse }.name)
        val gone = ThemeLibrary.apply(saved.raw, ThemeOp.Delete("mine")) { "z" } as ThemeOpResult.Saved
        assertEquals(null, StudioModel.activeAfterDelete("custom:mine", gone.removedId!!))
        val after = ThemeState(null, gone.themes, LibraryStatus.Empty, 0, AppearanceLoadStatus.Loaded)
        assertEquals("JARVIS", StudioModel.gallery(after).single { it.inUse }.name)
    }

    @Test fun anUnreadableOrNewerLibraryNeverBlocksTheGalleryAndIsNeverOverwrittenByAChange() {
        for (raw in listOf("not json", "{\"v\":99,\"themes\":[]}")) {
            val s = ThemeStateFactory.fromStored(null, raw)
            assertEquals(4, StudioModel.gallery(s).size)
            assertTrue(s.hasReadProblem)
        }
        val future = ThemeLibrary.apply("{\"v\":99,\"themes\":[]}", ThemeOp.Duplicate(ThemeFixtures.aurora)) { "a" }
        assertEquals(ThemeOpResult.Refused(ThemeRefusal.FutureVersion), future)
    }
}
