package dev.jarvis.assistant.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import dev.jarvis.assistant.ui.glass.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jarvis.assistant.settings.AppearanceViewModel
import dev.jarvis.assistant.settings.OrbColorCodec
import dev.jarvis.assistant.settings.OrbLook
import dev.jarvis.assistant.settings.OrbLookLevels
import dev.jarvis.assistant.ui.components.JarvisCard
import dev.jarvis.assistant.ui.components.SectionHeader
import dev.jarvis.assistant.ui.components.SliderRow
import dev.jarvis.assistant.ui.orb.JarvisOrb
import dev.jarvis.assistant.ui.orb.LocalOrbColor
import dev.jarvis.assistant.ui.orb.LocalOrbLook
import dev.jarvis.assistant.ui.orb.OrbState
import kotlinx.coroutines.delay

/**
 * Appearance → Orb colour. A live preview orb and the colour wheel (hue and saturation; lightness is fixed so the orb stays
 * visible). The choice is saved a moment after the finger stops, and "Use theme colour" removes it. The error orb stays red.
 */
@Composable
fun OrbColorCard(vm: AppearanceViewModel) {
    val saved by vm.orbColor.collectAsStateWithLifecycle()
    // The wheel's own position while the finger is down; null until touched, so the saved colour is what is shown at first.
    var picked by rememberSaveable { mutableStateOf<Pair<Float, Float>?>(null) }
    val shown: Int? = picked?.let { OrbColorCodec.fromWheel(it.first, it.second) } ?: saved.color
    val wheel = picked ?: saved.color?.let { OrbColorCodec.toWheel(it) }

    LaunchedEffect(picked) {
        val p = picked ?: return@LaunchedEffect
        delay(400) // save once the finger has rested, not on every move
        vm.setOrbColor(OrbColorCodec.fromWheel(p.first, p.second))
    }

    val orbVisible by vm.orbVisible.collectAsStateWithLifecycle()
    JarvisCard {
        SectionHeader("Show the orb")
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                "The glowing orb on the home screen and behind your chat. Off: no orb, and replies appear straight away.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(end = 12.dp),
            )
            Switch(
                checked = orbVisible.visible,
                onCheckedChange = { vm.setOrbVisible(it) },
                enabled = orbVisible.loaded,
                modifier = Modifier.semantics { contentDescription = "Show the orb" },
            )
        }
    }
    JarvisCard {
        SectionHeader("Orb colour")
        Text(
            "Pick the colour of the JARVIS orb. By default it follows your theme.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CompositionLocalProvider(LocalOrbColor provides (shown?.let { Color(it) } ?: LocalOrbColor.current)) {
                JarvisOrb(OrbState.Idle, size = 150.dp)
            }
        }
        ColorWheel(wheel?.first ?: 210f, wheel?.second ?: 0f) { h, s -> if (saved.loaded) picked = h to s }
        if (!saved.loaded) {
            Text(
                "Your saved colour couldn't be read yet, so changes are paused.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(
            onClick = { picked = null; vm.setOrbColor(null) },
            enabled = saved.loaded && (saved.color != null || picked != null),
        ) { Text("Use theme colour") }
    }

    OrbLookCard(vm)
}

/**
 * Appearance → Orb darkness and glow. Two sliders, 0 to 10. Until one is moved nothing is stored and the orb looks as it always
 * has ("Automatic": plain on a dark screen, deeper and less glowy on a light one). A moved slider is saved a moment after the
 * finger stops and then applies on dark and light screens alike; "Use automatic look" clears both.
 */
@Composable
private fun OrbLookCard(vm: AppearanceViewModel) {
    val saved by vm.orbLook.collectAsStateWithLifecycle()
    val lightScreen = MaterialTheme.colorScheme.background.luminance() > 0.5f
    // The slider positions while the finger is down; null until touched, so what is saved (or automatic) is shown at first.
    var darkPick by rememberSaveable { mutableStateOf<Int?>(null) }
    var glowPick by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(darkPick) {
        val v = darkPick ?: return@LaunchedEffect
        delay(400)
        vm.setOrbDarkness(v)
    }
    LaunchedEffect(glowPick) {
        val v = glowPick ?: return@LaunchedEffect
        delay(400)
        vm.setOrbGlow(v)
    }
    val levels = saved.levels
    val darkness = darkPick ?: levels.darkness
    val glow = glowPick ?: levels.glow
    JarvisCard {
        SectionHeader("Orb darkness and glow")
        Text(
            "Make the orb deeper in colour or calmer in glow. Automatic keeps it plain on dark screens and deeper on light ones.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CompositionLocalProvider(LocalOrbLook provides OrbLookLevels(darkness, glow)) {
                JarvisOrb(OrbState.Idle, size = 120.dp)
            }
        }
        val dLevel = OrbLook.shownDarkness(darkness, lightScreen)
        SliderRow(
            title = "Orb darkness",
            valueLabel = if (darkness == null) "Automatic" else OrbLook.percent(dLevel),
            value = dLevel,
            max = OrbLook.MAX_LEVEL,
            onValueChange = { if (saved.loaded) darkPick = it },
        )
        val gLevel = OrbLook.shownGlow(glow, lightScreen)
        SliderRow(
            title = "Orb glow",
            valueLabel = if (glow == null) "Automatic" else OrbLook.percent(gLevel),
            value = gLevel,
            max = OrbLook.MAX_LEVEL,
            onValueChange = { if (saved.loaded) glowPick = it },
        )
        if (!saved.loaded) {
            Text(
                "Your saved orb look couldn't be read yet, so changes are paused.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(
            onClick = { darkPick = null; glowPick = null; vm.setOrbDarkness(null); vm.setOrbGlow(null) },
            enabled = saved.loaded && (levels.darkness != null || levels.glow != null || darkPick != null || glowPick != null),
        ) { Text("Use automatic look") }
    }
}
