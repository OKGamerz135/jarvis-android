package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioModelTest {
    private val a = ThemeFixtures.full
    private val b = ThemeFixtures.full.copy(id = "22222222-2222-3333-4444-555555555555", name = "Second")

    private fun state(active: String?, vararg themes: ThemeSpec) = ThemeState(active, themes.toList(), LibraryStatus.Ok, 0, AppearanceLoadStatus.Loaded)

    @Test fun galleryListsBuiltInsFirstThenCustomInSavedOrder() {
        val g = StudioModel.gallery(state(null, a, b))
        assertEquals(listOf("JARVIS", "Aurora", "Ember", "Graphite", "My theme", "Second"), g.map { it.name })
        assertEquals(listOf(false, false, false, false, true, true), g.map { it.custom })
    }

    @Test fun exactlyOneRowIsInUse_andNothingStoredMeansJarvis() {
        assertEquals(listOf("JARVIS"), StudioModel.gallery(state(null, a)).filter { it.inUse }.map { it.name })
        assertEquals(listOf("Ember"), StudioModel.gallery(state("preset:ember", a)).filter { it.inUse }.map { it.name })
        assertEquals(listOf("Second"), StudioModel.gallery(state("custom:${b.id}", a, b)).filter { it.inUse }.map { it.name })
    }

    @Test fun aDanglingCustomReferenceCountsAsJarvis() {
        assertEquals(listOf("JARVIS"), StudioModel.gallery(state("custom:gone", a)).filter { it.inUse }.map { it.name })
    }

    @Test fun theLimitIsTwelve() {
        assertTrue(StudioModel.canAddMore(11))
        assertFalse(StudioModel.canAddMore(12))
        assertEquals("3 of 12 of your own themes", StudioModel.countLabel(3))
    }

    @Test fun everyRefusalHasAPlainMessage() {
        val reasons = listOf(
            ThemeRefusal.Name(NameProblem.Duplicate), ThemeRefusal.LimitReached, ThemeRefusal.NotFound,
            ThemeRefusal.FutureVersion, ThemeRefusal.InvalidId,
        )
        for (r in reasons) assertTrue(StudioModel.refusalMessage(r).isNotBlank())
        assertEquals(NameProblem.Reserved.message, StudioModel.refusalMessage(ThemeRefusal.Name(NameProblem.Reserved)))
    }

    @Test fun deletingTheThemeInUseClearsTheChoice_otherwiseKeepsIt() {
        assertNull(StudioModel.activeAfterDelete("custom:abc", "abc"))
        assertEquals("custom:abc", StudioModel.activeAfterDelete("custom:abc", "xyz"))
        assertEquals("preset:ember", StudioModel.activeAfterDelete("preset:ember", "abc"))
        assertNull(StudioModel.activeAfterDelete(null, "abc"))
    }

    @Test fun libraryOperationsBehindTheStudioWork_duplicateRenameDelete() {
        var n = 0
        val ids = { "id-${++n}" }
        val raw1 = (ThemeLibrary.apply(null, ThemeOp.Duplicate(ThemeFixtures.aurora), ids) as ThemeOpResult.Saved)
        assertEquals("Aurora copy", raw1.affected?.name)
        val raw2 = (ThemeLibrary.apply(raw1.raw, ThemeOp.Rename(raw1.affected!!.id, "Mine"), ids) as ThemeOpResult.Saved)
        assertEquals("Mine", raw2.affected?.name)
        val del = (ThemeLibrary.apply(raw2.raw, ThemeOp.Delete(raw2.affected!!.id), ids) as ThemeOpResult.Saved)
        assertEquals(0, del.themes.size)
        assertEquals(raw2.affected!!.id, del.removedId)
        assertTrue(ThemeLibrary.apply(del.raw, ThemeOp.Delete("nope"), ids) is ThemeOpResult.Refused)
    }

    @Test fun savedMessagesNameTheTheme() {
        assertTrue(StudioModel.savedMessage(ThemeOp.Duplicate(a), "X copy").contains("X copy"))
        assertEquals("Theme deleted.", StudioModel.savedMessage(ThemeOp.Delete("x"), null))
    }
}
