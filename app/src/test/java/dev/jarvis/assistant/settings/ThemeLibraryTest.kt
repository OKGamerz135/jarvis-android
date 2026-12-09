package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeLibraryTest {
    private var counter = 0
    private fun id() = "id-${++counter}"
    private fun draft(name: String) = ThemeFixtures.aurora.copy(id = "ignored", name = name)

    private fun saved(r: ThemeOpResult) = r as ThemeOpResult.Saved
    private fun refused(r: ThemeOpResult) = (r as ThemeOpResult.Refused).reason

    private fun create(raw: String?, name: String) = ThemeLibrary.apply(raw, ThemeOp.Create(draft(name)), ::id)

    @Test fun createAssignsAFreshIdAndStoresTheTheme() {
        val r = saved(create(null, "  First  "))
        assertEquals("First", r.affected!!.name)
        assertEquals("id-1", r.affected!!.id)
        assertEquals(listOf("First"), ThemeCodec.decode(r.raw).themes.map { it.name })
    }

    @Test fun createRefusesBadNames() {
        assertEquals(ThemeRefusal.Name(NameProblem.Blank), refused(create(null, " ")))
        assertEquals(ThemeRefusal.Name(NameProblem.Reserved), refused(create(null, "ember")))
        val raw = saved(create(null, "Dup")).raw
        assertEquals(ThemeRefusal.Name(NameProblem.Duplicate), refused(create(raw, "dup")))
    }

    @Test fun twelveThemesIsTheLimit() {
        var raw: String? = null
        repeat(12) { raw = saved(create(raw, "T$it")).raw }
        assertEquals(12, ThemeCodec.decode(raw).themes.size)
        assertEquals(ThemeRefusal.LimitReached, refused(create(raw, "One too many")))
        assertEquals(ThemeRefusal.LimitReached, refused(ThemeLibrary.apply(raw, ThemeOp.Duplicate(ThemeFixtures.ember), ::id)))
        assertEquals(12, ThemeLibrary.MAX_THEMES)
    }

    @Test fun createRefusesAnUnreadableThemeAndSavesNothing() {
        val unreadable = draft("Bad").copy(text = ColorPair(0xFF1A2A28.toInt(), 0xFFE8F3F0.toInt())) // dark-on-dark, light-on-light
        val r = ThemeLibrary.apply(null, ThemeOp.Create(unreadable), ::id)
        val reason = refused(r) as ThemeRefusal.Unreadable
        assertTrue(reason.report.blocked.isNotEmpty())
    }

    @Test fun warningsDoNotPreventSaving() {
        // The candidate presets carry only "bubbles look alike" style warnings.
        val r = saved(create(null, "Warn ok"))
        assertTrue(r.affected != null)
    }

    @Test fun updateReplacesInPlaceAndKeepsOrder() {
        var raw = saved(create(null, "A")).raw
        raw = saved(create(raw, "B")).raw
        val b = ThemeCodec.decode(raw).themes[1]
        val r = saved(ThemeLibrary.apply(raw, ThemeOp.Update(b.copy(name = "B2", accent = 0xFF112233.toInt())), ::id))
        assertEquals(listOf("A", "B2"), r.themes.map { it.name })
        assertEquals(0xFF112233.toInt(), r.themes[1].accent)
    }

    @Test fun updateOfAMissingThemeIsRefused() {
        assertEquals(ThemeRefusal.NotFound, refused(ThemeLibrary.apply(null, ThemeOp.Update(draft("x").copy(id = "nope")), ::id)))
    }

    @Test fun updateMayKeepItsOwnNameButNotTakeAnothers() {
        var raw = saved(create(null, "A")).raw
        raw = saved(create(raw, "B")).raw
        val (a, b) = ThemeCodec.decode(raw).themes
        saved(ThemeLibrary.apply(raw, ThemeOp.Update(a.copy(name = "a")), ::id)) // same name, different case: still itself
        assertEquals(ThemeRefusal.Name(NameProblem.Duplicate), refused(ThemeLibrary.apply(raw, ThemeOp.Update(b.copy(name = "A")), ::id)))
    }

    @Test fun duplicateOfAPresetOrACustomThemeGetsACopyName() {
        val first = saved(ThemeLibrary.apply(null, ThemeOp.Duplicate(ThemeFixtures.ember), ::id))
        assertEquals("Ember copy", first.affected!!.name)
        val second = saved(ThemeLibrary.apply(first.raw, ThemeOp.Duplicate(ThemeFixtures.ember), ::id))
        assertEquals("Ember copy 2", second.affected!!.name)
        val ofCustom = saved(ThemeLibrary.apply(second.raw, ThemeOp.Duplicate(first.affected!!), ::id))
        assertEquals("Ember copy 3", ofCustom.affected!!.name)
        assertTrue(ofCustom.themes.map { it.id }.toSet().size == 3)
    }

    @Test fun duplicateCopiesEverySeedExceptIdAndName() {
        val r = saved(ThemeLibrary.apply(null, ThemeOp.Duplicate(ThemeFixtures.full), ::id))
        assertEquals(ThemeFixtures.full.opaque().copy(id = r.affected!!.id, name = "My theme copy"), r.affected)
    }

    @Test fun renameChangesOnlyTheName() {
        val raw = saved(create(null, "Old")).raw
        val t = ThemeCodec.decode(raw).themes.single()
        val r = saved(ThemeLibrary.apply(raw, ThemeOp.Rename(t.id, "  New name "), ::id))
        assertEquals(t.copy(name = "New name"), r.affected)
    }

    @Test fun renameRules() {
        var raw = saved(create(null, "A")).raw
        raw = saved(create(raw, "B")).raw
        val (a, _) = ThemeCodec.decode(raw).themes
        assertEquals(ThemeRefusal.Name(NameProblem.Duplicate), refused(ThemeLibrary.apply(raw, ThemeOp.Rename(a.id, "b"), ::id)))
        assertEquals(ThemeRefusal.Name(NameProblem.Reserved), refused(ThemeLibrary.apply(raw, ThemeOp.Rename(a.id, "Jarvis"), ::id)))
        assertEquals(ThemeRefusal.Name(NameProblem.TooLong), refused(ThemeLibrary.apply(raw, ThemeOp.Rename(a.id, "x".repeat(41)), ::id)))
        assertEquals(ThemeRefusal.NotFound, refused(ThemeLibrary.apply(raw, ThemeOp.Rename("nope", "Z"), ::id)))
        saved(ThemeLibrary.apply(raw, ThemeOp.Rename(a.id, "A"), ::id)) // renaming to its own name is allowed
    }

    @Test fun deleteRemovesAndReportsTheRemovedId() {
        var raw = saved(create(null, "A")).raw
        raw = saved(create(raw, "B")).raw
        val (a, b) = ThemeCodec.decode(raw).themes
        val r = saved(ThemeLibrary.apply(raw, ThemeOp.Delete(a.id), ::id))
        assertEquals(listOf(b), r.themes)
        assertEquals(a.id, r.removedId)
        assertNull(r.affected)
        assertEquals(ThemeRefusal.NotFound, refused(ThemeLibrary.apply(r.raw, ThemeOp.Delete(a.id), ::id)))
    }

    @Test fun deletingTheActiveThemeLeavesTheDefaultActive() {
        val raw = saved(create(null, "A")).raw
        val t = ThemeCodec.decode(raw).themes.single()
        val r = saved(ThemeLibrary.apply(raw, ThemeOp.Delete(t.id), ::id))
        assertEquals(ThemeRef.DEFAULT, ThemeRef.resolve("custom:${t.id}", r.themes))
    }

    @Test fun deletingTheLastThemeLeavesAValidEmptyLibrary() {
        val raw = saved(create(null, "A")).raw
        val t = ThemeCodec.decode(raw).themes.single()
        val r = saved(ThemeLibrary.apply(raw, ThemeOp.Delete(t.id), ::id))
        assertEquals(LibraryStatus.Empty, ThemeCodec.decode(r.raw).status)
    }

    @Test fun anIdCollisionOrBadIdFromTheSourceIsRefusedNotOverwritten() {
        val raw = saved(create(null, "A")).raw
        assertEquals(ThemeRefusal.InvalidId, refused(ThemeLibrary.apply(raw, ThemeOp.Create(draft("B")), { "id-1" })))
        assertEquals(ThemeRefusal.InvalidId, refused(ThemeLibrary.apply(raw, ThemeOp.Create(draft("B")), { "bad id" })))
    }

    @Test fun anewerVersionIsNeverOverwritten() {
        val future = "{\"v\":2,\"themes\":[]}"
        for (op in listOf(ThemeOp.Create(draft("A")), ThemeOp.Duplicate(ThemeFixtures.ember), ThemeOp.Rename("x", "y"), ThemeOp.Delete("x"))) {
            assertEquals(ThemeRefusal.FutureVersion, refused(ThemeLibrary.apply(future, op, ::id)))
        }
    }

    @Test fun corruptTextIsReplacedOnlyWhenSomethingIsSaved() {
        val r = saved(create("this is not json", "Fresh"))
        assertEquals(listOf("Fresh"), ThemeCodec.decode(r.raw).themes.map { it.name })
    }

    @Test fun unreadableEntriesAreDroppedOnASaveAndReported() {
        val good = ThemeCodec.encode(listOf(ThemeFixtures.full)).removePrefix("{\"v\":1,\"themes\":[").removeSuffix("]}")
        val raw = "{\"v\":1,\"themes\":[{\"id\":\"broken\"},$good]}"
        val r = saved(create(raw, "New"))
        assertEquals(1, r.droppedEntries)
        assertEquals(2, r.themes.size)
        assertEquals(0, ThemeCodec.decode(r.raw).droppedEntries)
    }

    @Test fun everyResultIsAlwaysValidAgain() {
        var raw: String? = null
        repeat(5) { raw = saved(create(raw, "T$it")).raw }
        val state = ThemeCodec.decode(raw)
        assertEquals(0, state.droppedEntries)
        assertEquals(5, state.themes.size)
    }
}
