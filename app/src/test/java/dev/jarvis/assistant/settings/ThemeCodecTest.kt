package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeCodecTest {
    private val full = ThemeFixtures.full
    private val minimal = ThemeFixtures.aurora.copy(id = "minimal-id", name = "Minimal")

    @Test fun nothingStoredIsEmpty() {
        val s = ThemeCodec.decode(null)
        assertEquals(LibraryStatus.Empty, s.status)
        assertTrue(s.themes.isEmpty())
    }

    @Test fun roundTripKeepsEveryField() {
        val back = ThemeCodec.decode(ThemeCodec.encode(listOf(full, minimal))).themes
        assertEquals(listOf(full.opaque(), minimal.opaque()), back)
    }

    @Test fun anEmptyListRoundTripsAsEmpty() {
        val s = ThemeCodec.decode(ThemeCodec.encode(emptyList()))
        assertEquals(LibraryStatus.Empty, s.status)
    }

    @Test fun encodingIsDeterministicAndCarriesTheVersion() {
        val a = ThemeCodec.encode(listOf(full))
        assertEquals(a, ThemeCodec.encode(listOf(full)))
        assertTrue(a.startsWith("{\"v\":1,\"themes\":["))
        assertTrue(a.contains("\"bgDark\":\"#04100F\""))
    }

    @Test fun optionalFieldsAreOmittedWhenNull() {
        val raw = ThemeCodec.encode(listOf(minimal))
        for (k in listOf("chatBgDark", "chatBgLight", "userBubble", "assistantBubble", "textDark", "textLight")) assertFalse(k, raw.contains(k))
    }

    @Test fun namesWithQuotesAndUnicodeSurvive() {
        val t = minimal.copy(name = "Say \"hi\" \\ é 😀")
        val back = ThemeCodec.decode(ThemeCodec.encode(listOf(t))).themes
        assertEquals(t.name, back.single().name)
    }

    @Test fun garbageIsCorruptAndNeverThrows() {
        for (raw in listOf("", "not json", "{", "[]", "null", "{\"v\":1}", "{\"v\":1,\"themes\":{}}", "{\"themes\":[]}", "{\"v\":\"1\",\"themes\":[]}",
            "{\"v\":1,\"themes\":[]} trailing", "{\"v\":1.5,\"themes\":[]}", "{\"v\":0,\"themes\":[]}", "\u0000")) {
            val s = ThemeCodec.decode(raw)
            assertEquals(raw, LibraryStatus.Corrupt, s.status)
            assertTrue(s.themes.isEmpty())
        }
    }

    @Test fun deepNestingAndHugeInputAreCorruptNotACrash() {
        assertEquals(LibraryStatus.Corrupt, ThemeCodec.decode("[".repeat(10_000) + "]".repeat(10_000)).status)
        assertEquals(LibraryStatus.Corrupt, ThemeCodec.decode("x".repeat(300_000)).status)
    }

    @Test fun aNewerVersionIsRecognisedAndYieldsNoThemes() {
        val s = ThemeCodec.decode("{\"v\":2,\"themes\":[{\"anything\":true}]}")
        assertEquals(LibraryStatus.FutureVersion, s.status)
        assertTrue(s.themes.isEmpty())
    }

    @Test fun oneBadEntryIsSkippedAndTheRestLoad() {
        val good = ThemeCodec.encode(listOf(full)).removePrefix("{\"v\":1,\"themes\":[").removeSuffix("]}")
        val raw = "{\"v\":1,\"themes\":[{\"id\":\"x\"},$good,42,\"str\",null]}"
        val s = ThemeCodec.decode(raw)
        assertEquals(LibraryStatus.Ok, s.status)
        assertEquals(listOf(full.opaque()), s.themes)
        assertEquals(4, s.droppedEntries)
    }

    private fun entry(mutate: (String) -> String): ThemeLibraryState =
        ThemeCodec.decode(mutate(ThemeCodec.encode(listOf(full))))

    @Test fun entriesWithBadColoursOrHalfPairsAreDropped() {
        assertEquals(1, entry { it.replace("\"accent\":\"#2DD4A7\"", "\"accent\":\"2DD4A7\"") }.droppedEntries)
        assertEquals(1, entry { it.replace("\"accent\":\"#2DD4A7\"", "\"accent\":\"#2DD4A7FF\"") }.droppedEntries)
        assertEquals(1, entry { it.replace("\"accent\":\"#2DD4A7\"", "\"accent\":12") }.droppedEntries)
        assertEquals(1, entry { it.replace(",\"chatBgLight\":\"#E8F3F0\"", "") }.droppedEntries)
        assertEquals(1, entry { it.replace(",\"textDark\":\"#E6F4F1\"", "") }.droppedEntries)
        assertEquals(1, entry { it.replace("\"bgLight\":\"#F2F9F7\"", "\"bgLight\":\"#GGGGGG\"") }.droppedEntries)
    }

    @Test fun entriesWithBadIdsOrNamesAreDropped() {
        assertEquals(1, entry { it.replace(full.id, "has space") }.droppedEntries)
        assertEquals(1, entry { it.replace("\"name\":\"My theme\"", "\"name\":\"\"") }.droppedEntries)
        assertEquals(1, entry { it.replace("\"name\":\"My theme\"", "\"name\":\"JARVIS\"") }.droppedEntries)
        assertEquals(1, entry { it.replace("\"name\":\"My theme\"", "\"name\":\"  padded  \"") }.droppedEntries) // never written by this code
    }

    @Test fun unknownTextSizeIsDefaultAndUnknownFieldsAreIgnored() {
        val s = entry { it.replace("\"textSize\":\"large\"", "\"textSize\":\"gigantic\",\"futureField\":{\"a\":[1,2]}") }
        assertEquals(TextSize.Default, s.themes.single().textSize)
        assertEquals(0, s.droppedEntries)
    }

    @Test fun duplicateIdsAndDuplicateNamesKeepTheFirst() {
        val a = full
        val b = full.copy(name = "Other")                          // same id
        val c = full.copy(id = "another-id", name = "my  THEME")   // same name once normalised
        val raw = ThemeCodec.encode(listOf(a, b, c).map { it })
        val s = ThemeCodec.decode(raw)
        assertEquals(listOf(a.opaque()), s.themes)
        assertEquals(2, s.droppedEntries)
    }

    @Test fun moreThanTheLimitKeepsTheFirstTwelve() {
        val many = (1..15).map { minimal.copy(id = "id-$it", name = "Theme $it") }
        val s = ThemeCodec.decode(ThemeCodec.encode(many))
        assertEquals(12, s.themes.size)
        assertEquals(3, s.droppedEntries)
        assertEquals("Theme 1", s.themes.first().name)
    }

    @Test fun decodingNeverChangesAnythingItReads() {
        // Reading is pure: the same text always decodes to the same result, and encode(decode(x)) is only ever written on a save.
        val raw = ThemeCodec.encode(listOf(full))
        assertEquals(ThemeCodec.decode(raw), ThemeCodec.decode(raw))
    }
}
