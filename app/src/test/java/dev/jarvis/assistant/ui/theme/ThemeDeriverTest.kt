package dev.jarvis.assistant.ui.theme

import dev.jarvis.assistant.settings.ColorPair
import dev.jarvis.assistant.settings.RoleOwner
import dev.jarvis.assistant.settings.ThemeFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeDeriverTest {
    private val modes = listOf(PaletteMode.Dark, PaletteMode.Light)
    private fun c(rgb: Int) = rgb or (0xFF shl 24)

    @Test fun ownershipTableCoversEveryRoleExactlyOnce() {
        val any = ThemeDeriver.derive(ThemeFixtures.aurora, PaletteMode.Dark)
        assertEquals(any.roles.asNamedMap().keys, ThemeOwnership.roles.keys)
        assertEquals(any.chat.asNamedMap().keys, ThemeOwnership.chat.keys)
    }

    @Test fun fixedRolesAreTheShippedJarvisValuesInEveryTheme() {
        for (spec in ThemeFixtures.candidates + ThemeFixtures.full) for (mode in modes) {
            val jarvis = (if (mode == PaletteMode.Dark) JarvisPalettes.dark(0) else JarvisPalettes.light(0)).asNamedMap()
            val derived = ThemeDeriver.derive(spec, mode).roles.asNamedMap()
            for ((name, owner) in ThemeOwnership.roles) if (owner == RoleOwner.Fixed) assertEquals("$name $mode", jarvis[name], derived[name])
        }
    }

    @Test fun everyDerivedColourIsOpaque() {
        for (spec in ThemeFixtures.candidates + ThemeFixtures.full) for (mode in modes) {
            val d = ThemeDeriver.derive(spec, mode)
            for ((n, v) in d.roles.asNamedMap() + d.chat.asNamedMap()) assertEquals("$n", 0xFF, v ushr 24)
        }
    }

    @Test fun derivationIsDeterministic() {
        for (mode in modes) assertEquals(ThemeDeriver.derive(ThemeFixtures.full, mode), ThemeDeriver.derive(ThemeFixtures.full, mode))
    }

    @Test fun theBackgroundSeedsAreSeparateValuesUsedAsGiven() {
        val spec = ThemeFixtures.aurora
        assertEquals(c(0x04100F), ThemeDeriver.derive(spec, PaletteMode.Dark).roles.background)
        assertEquals(c(0xF2F9F7), ThemeDeriver.derive(spec, PaletteMode.Light).roles.background)
        assertEquals(c(0x04100F), ThemeDeriver.derive(spec, PaletteMode.Dark).roles.surface)
        // Changing only the Light seed never changes the Dark variant.
        val changed = spec.copy(background = spec.background.withLight(c(0xEEF6F2)))
        assertEquals(ThemeDeriver.derive(spec, PaletteMode.Dark), ThemeDeriver.derive(changed, PaletteMode.Dark))
        assertNotEquals(ThemeDeriver.derive(spec, PaletteMode.Light), ThemeDeriver.derive(changed, PaletteMode.Light))
    }

    @Test fun aUserTextColourIsUsedExactlyAsGivenAndDrivesTheTextRoles() {
        val spec = ThemeFixtures.full
        for (mode in modes) {
            val want = spec.text!!.pick(mode == PaletteMode.Dark)
            val d = ThemeDeriver.derive(spec, mode)
            assertEquals(want, d.roles.onBackground)
            assertEquals(want, d.roles.onSurface)
            assertEquals(want, d.chat.onAssistant)
        }
    }

    @Test fun withoutATextColourTheTextIsAutomaticAndReadable() {
        for (spec in ThemeFixtures.candidates) for (mode in modes) {
            val r = ThemeDeriver.derive(spec, mode).roles
            assertTrue(Contrast.ratio(r.onBackground, r.background) >= 4.5)
            assertTrue(Contrast.ratio(r.onBackground, r.surfaceContainerHighest) >= 4.5)
        }
    }

    @Test fun secondaryTextIsDerivedFromTheTextColour() {
        val d = ThemeDeriver.derive(ThemeFixtures.full, PaletteMode.Dark).roles
        assertNotEquals(d.onSurface, d.onSurfaceVariant)
        assertTrue(Contrast.ratio(d.onSurfaceVariant, d.surfaceContainerHighest) >= 4.5)
    }

    @Test fun onColoursAreNeverUserOwnedAndAlwaysReadable() {
        for (spec in ThemeFixtures.candidates + ThemeFixtures.full) for (mode in modes) {
            val r = ThemeDeriver.derive(spec, mode).roles
            assertTrue(Contrast.ratio(r.onPrimary, r.primary) >= 4.5)
            assertTrue(Contrast.ratio(r.onSecondary, r.secondary) >= 4.5)
            assertTrue(Contrast.ratio(r.onPrimaryContainer, r.primaryContainer) >= 4.5)
            assertTrue(Contrast.ratio(r.onSecondaryContainer, r.secondaryContainer) >= 4.5)
            assertTrue(Contrast.ratio(r.onError, r.error) >= 4.5)
        }
    }

    @Test fun adjustmentsAreRecordedExactlyWhenTheSeedChanged() {
        // A seed that is already readable in Dark is left alone and not listed.
        val dark = ThemeDeriver.derive(ThemeFixtures.aurora, PaletteMode.Dark)
        assertTrue(dark.adjustments.isEmpty())
        assertEquals(ThemeFixtures.aurora.accent, dark.roles.primary)
        // In Light it must darken, and the change is listed with the before and after.
        val light = ThemeDeriver.derive(ThemeFixtures.aurora, PaletteMode.Light)
        val accent = light.adjustments.single { it.seed == "accent" }
        assertEquals(ThemeFixtures.aurora.accent, accent.from)
        assertEquals(light.roles.primary, accent.to)
        assertEquals(PaletteMode.Light, accent.mode)
        assertTrue(Contrast.ratio(light.roles.primary, light.roles.surfaceContainerHighest) >= 4.5)
        assertTrue(Contrast.ratio(light.roles.primary, light.roles.background) >= 4.5)
    }

    @Test fun withoutChatCustomisationTheChatPaletteIsTheD4Mapping() {
        for (spec in ThemeFixtures.candidates) for (mode in modes) {
            val d = ThemeDeriver.derive(spec, mode)
            assertEquals(ChatPalette.defaultFor(d.roles), d.chat)
        }
    }

    @Test fun theD4ChatMappingNamesTheRolesTheBubblesReadToday() {
        val r = JarvisPalettes.dark(c(0x060B1A))
        val chat = ChatPalette.defaultFor(r)
        assertEquals(r.primaryContainer, chat.userFill)
        assertEquals(r.primary, chat.userBorder)
        assertEquals(r.onPrimaryContainer, chat.onUser)
        assertEquals(r.surfaceContainerHigh, chat.assistantFill)
        assertEquals(r.outlineVariant, chat.assistantBorder)
        assertEquals(r.onSurface, chat.onAssistant)
        assertEquals(r.background, chat.chatBackground)
    }

    @Test fun theChatBackgroundOnlyChangesTheChatArea() {
        val base = ThemeFixtures.aurora
        val custom = base.copy(chatBackground = ColorPair(c(0x0A2420), c(0xE0F0EB)))
        for (mode in modes) {
            val a = ThemeDeriver.derive(base, mode)
            val b = ThemeDeriver.derive(custom, mode)
            assertEquals(a.roles, b.roles)
            assertNotEquals(a.chat.chatBackground, b.chat.chatBackground)
        }
    }

    @Test fun bubbleTintsChangeOnlyTheirBubbleAndKeepEdgesReadable() {
        val spec = ThemeFixtures.aurora.copy(userBubble = c(0xFF6B6B), assistantBubble = c(0x6BFFB0))
        for (mode in modes) {
            val plain = ThemeDeriver.derive(ThemeFixtures.aurora, mode)
            val d = ThemeDeriver.derive(spec, mode)
            assertEquals(plain.roles, d.roles)
            assertNotEquals(plain.chat.userFill, d.chat.userFill)
            assertNotEquals(plain.chat.assistantFill, d.chat.assistantFill)
            assertTrue(Contrast.ratio(d.chat.onUser, d.chat.userFill) >= 4.5)
            assertTrue(Contrast.ratio(d.chat.userBorder, d.chat.chatBackground) >= 3.0)
            assertTrue(Contrast.ratio(d.chat.assistantBorder, d.chat.chatBackground) >= 3.0)
        }
    }

    @Test fun alphaInASeedIsIgnoredAndTreatedAsOpaque() {
        val translucent = ThemeFixtures.aurora.copy(accent = 0x802DD4A7.toInt())
        for (mode in modes) assertEquals(ThemeDeriver.derive(ThemeFixtures.aurora, mode), ThemeDeriver.derive(translucent, mode))
    }
}
