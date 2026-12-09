package dev.jarvis.assistant.ui.theme

import dev.jarvis.assistant.settings.ColorPair
import dev.jarvis.assistant.settings.ThemeNames
import dev.jarvis.assistant.settings.ThemeRef
import dev.jarvis.assistant.settings.ThemeSpec
import dev.jarvis.assistant.settings.TextSize
import dev.jarvis.assistant.settings.ThemeVariants

/** A built-in theme as listed in the gallery. */
data class PresetInfo(val id: String, val name: String)

/**
 * A theme ready to be drawn: both variants fully worked out. [id] is the theme that was asked for, or the default when what was
 * asked for no longer exists. Pure data; the Compose side only picks a variant and maps it onto Material.
 */
data class ResolvedTheme(
    val id: ThemeRef,
    val name: String,
    val dark: DerivedTheme,
    val light: DerivedTheme,
    val textSize: TextSize,
    val supports: ThemeVariants = ThemeVariants.Both,
) {
    fun variant(darkTheme: Boolean): DerivedTheme = if (darkTheme) dark else light
}

/**
 * The built-in themes: JARVIS plus Aurora, Ember and Graphite (decided in the D-5 review).
 *
 * JARVIS is NOT derived. Its colours are the hand-tuned literals in [JarvisPalettes] with the app background supplied from
 * XML, exactly as before D-5, so the default look cannot drift. The other three are seed sets run through [ThemeDeriver].
 * [jarvisSeeds] is only the starting point for duplicating JARVIS into an editable custom theme: a copy is an approximation
 * of JARVIS, not an identical one.
 */
object ThemePresets {
    const val JARVIS = ThemeRef.DEFAULT_PRESET_ID

    private fun c(rgb: Int) = rgb or (0xFF shl 24)

    /** Seed sets for the derived presets. Ids are the stable `preset:<id>` values. */
    val aurora = ThemeSpec("aurora", "Aurora", c(0x2DD4A7), c(0x7C9CFF), ColorPair(c(0x04100F), c(0xF2F9F7)))
    val ember = ThemeSpec("ember", "Ember", c(0xFF9A3D), c(0xF2C14E), ColorPair(c(0x120A06), c(0xFBF5EF)))
    val graphite = ThemeSpec("graphite", "Graphite", c(0xB8C0CC), c(0x8EA2C8), ColorPair(c(0x0C0D10), c(0xF5F6F8)))

    private val derived: List<ThemeSpec> = listOf(aurora, ember, graphite)

    /** The gallery order: JARVIS first. */
    val all: List<PresetInfo> = listOf(PresetInfo(JARVIS, "JARVIS")) + derived.map { PresetInfo(it.id, it.name) }

    val ids: Set<String> = all.map { it.id }.toSet()

    /** The editable starting point for "Duplicate" on a preset. For JARVIS this is a derived approximation (see above). */
    fun specFor(id: String, jarvisBackground: ColorPair): ThemeSpec? =
        if (id == JARVIS) jarvisSeeds(jarvisBackground) else derived.firstOrNull { it.id == id }

    fun jarvisSeeds(jarvisBackground: ColorPair): ThemeSpec =
        ThemeSpec(JARVIS, "JARVIS", c(0x4C9DFF), c(0x4FD8EB), jarvisBackground.opaque())

    /** JARVIS as shipped: the literal palettes, with the XML backgrounds and the D-4 chat mapping. */
    fun jarvis(jarvisBackground: ColorPair): ResolvedTheme {
        fun variant(mode: PaletteMode, roles: PaletteRoles) = DerivedTheme(mode, roles, ChatPalette.defaultFor(roles), emptyList())
        val bg = jarvisBackground.opaque()
        return ResolvedTheme(
            id = ThemeRef.DEFAULT,
            name = "JARVIS",
            dark = variant(PaletteMode.Dark, JarvisPalettes.dark(bg.dark)),
            light = variant(PaletteMode.Light, JarvisPalettes.light(bg.light)),
            textSize = TextSize.Default,
        )
    }

    internal fun resolvePreset(id: String, jarvisBackground: ColorPair): ResolvedTheme {
        val spec = derived.firstOrNull { it.id == id } ?: return jarvis(jarvisBackground)
        return resolveSpec(ThemeRef.Preset(spec.id), spec)
    }

    internal fun resolveSpec(ref: ThemeRef, spec: ThemeSpec): ResolvedTheme = ResolvedTheme(
        id = ref,
        name = spec.name,
        dark = ThemeDeriver.derive(spec, PaletteMode.Dark),
        light = ThemeDeriver.derive(spec, PaletteMode.Light),
        textSize = spec.textSize,
    )

    /** Names here must equal [ThemeNames.RESERVED]; a test pins that so a custom theme can never share a built-in's name. */
    internal val names: List<String> get() = all.map { it.name }
}

/** Turns "which theme is active" into a drawable theme. Never throws; anything unknown falls back to JARVIS. */
object ThemeResolver {
    /**
     * @param activeRaw the stored `appearance_theme_id` value, or null
     * @param customThemes the readable custom themes
     * @param jarvisBackground the two app backgrounds from XML, for JARVIS itself
     */
    fun resolve(activeRaw: String?, customThemes: List<ThemeSpec>, jarvisBackground: ColorPair): ResolvedTheme =
        when (val ref = ThemeRef.resolve(activeRaw, customThemes, ThemePresets.ids)) {
            is ThemeRef.Preset -> ThemePresets.resolvePreset(ref.id, jarvisBackground)
            is ThemeRef.Custom -> {
                val spec = customThemes.first { it.id == ref.id }
                ThemePresets.resolveSpec(ref, spec)
            }
        }

    /** True when the active theme is plain JARVIS, so the shipped palette path (no resolved theme) can be used unchanged. */
    fun isDefault(activeRaw: String?, customThemes: List<ThemeSpec>): Boolean =
        ThemeRef.resolve(activeRaw, customThemes, ThemePresets.ids) == ThemeRef.DEFAULT
}
