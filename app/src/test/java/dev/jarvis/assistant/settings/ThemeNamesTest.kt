package dev.jarvis.assistant.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeNamesTest {
    private fun ok(raw: String, existing: Set<String> = emptySet()) = (ThemeNames.check(raw, existing) as NameCheck.Ok).name
    private fun bad(raw: String, existing: Set<String> = emptySet()) = (ThemeNames.check(raw, existing) as NameCheck.Bad).problem

    @Test fun normalisesWhitespaceAndTrims() {
        assertEquals("My cool theme", ok("  My \t cool 　 theme \n"))
    }

    @Test fun normalisesToNfkc() {
        assertEquals("\u00C5ngstr\u00F6m", ok("A\u030Angstro\u0308m")) // decomposed input becomes the composed form
        assertEquals("ABC", ok("ＡＢＣ")) // full-width letters
    }

    @Test fun blankIsRefused() {
        assertEquals(NameProblem.Blank, bad(""))
        assertEquals(NameProblem.Blank, bad("   \t\n"))
    }

    @Test fun lengthLimitCountsCodePoints() {
        assertEquals(40, ok("a".repeat(40)).length)
        assertEquals(NameProblem.TooLong, bad("a".repeat(41)))
        // 40 emoji are 80 UTF-16 units but 40 characters to a person.
        val forty = "😀".repeat(40)
        assertEquals(forty, ok(forty))
        assertEquals(NameProblem.TooLong, bad("😀".repeat(41)))
    }

    @Test fun controlCharactersAreRefused() {
        assertEquals(NameProblem.ControlCharacters, bad("a\u0007b"))
        assertEquals(NameProblem.ControlCharacters, bad("a\u0000b"))
    }

    @Test fun builtInNamesAreReservedInAnyCase() {
        for (n in listOf("JARVIS", "jarvis", " Aurora ", "EMBER", "graphite")) assertEquals(n, NameProblem.Reserved, bad(n))
        assertEquals(listOf("JARVIS", "Aurora", "Ember", "Graphite"), ThemeNames.RESERVED)
    }

    @Test fun duplicatesAreCaseAndWhitespaceInsensitive() {
        val taken = setOf(ThemeNames.key("My theme"))
        assertEquals(NameProblem.Duplicate, bad("my  THEME", taken))
        assertEquals("My theme 2", ok("My theme 2", taken))
    }

    @Test fun keepingYourOwnNameIsNotADuplicate() {
        // The caller leaves the renamed theme out of the existing keys.
        assertEquals("Same", ok("Same", emptySet()))
    }

    @Test fun copyNamesCount() {
        assertEquals("Night copy", ThemeNames.copyName("Night", emptySet()))
        assertEquals("Night copy 2", ThemeNames.copyName("Night", setOf(ThemeNames.key("Night copy"))))
        assertEquals("Night copy 3", ThemeNames.copyName("Night", setOf(ThemeNames.key("Night copy"), ThemeNames.key("Night copy 2"))))
    }

    @Test fun copyOfABuiltInNameIsAFreeName() {
        assertEquals("JARVIS copy", ThemeNames.copyName("JARVIS", emptySet()))
    }

    @Test fun copyNameFitsTheLimitAndStaysValid() {
        val long = "x".repeat(40)
        val copy = ThemeNames.copyName(long, emptySet())
        assertTrue(copy.length <= 40)
        assertTrue(copy.endsWith(" copy"))
        val second = ThemeNames.copyName(long, setOf(ThemeNames.key(copy)))
        assertTrue(second.length <= 40 && second.endsWith(" copy 2"))
        assertTrue(ThemeNames.check(second, emptySet()) is NameCheck.Ok)
    }
}
