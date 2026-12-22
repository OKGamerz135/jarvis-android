package dev.jarvis.assistant.ui.tour

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.jarvis.assistant.ui.orb.JarvisOrb
import dev.jarvis.assistant.ui.orb.OrbState
import dev.jarvis.assistant.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay

/**
 * T-18. The welcome on a first run: the orb fades in on the plain background, then the words. A tap, Back or a few seconds end it;
 * the tour starts afterwards. It makes no request and changes nothing.
 */
@Composable
fun WelcomeOverlay(onEnded: () -> Unit, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val orbAlpha = remember { Animatable(if (reduced) 1f else 0f) }
    val textAlpha = remember { Animatable(if (reduced) 1f else 0f) }
    var ended by remember { mutableStateOf(false) }
    fun end() {
        if (!ended) {
            ended = true
            onEnded()
        }
    }
    LaunchedEffect(Unit) {
        if (!reduced) {
            orbAlpha.animateTo(1f, tween(WelcomeModel.ORB_FADE_MS))
            textAlpha.animateTo(1f, tween(WelcomeModel.TEXT_FADE_MS))
        }
    }
    LaunchedEffect(Unit) {
        delay(WelcomeModel.autoEndMs(reduced))
        end()
    }
    BackHandler(enabled = !ended) { end() }
    Box(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .semantics { paneTitle = "Welcome to JARVIS" }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Continue", role = Role.Button) { end() },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            JarvisOrb(OrbState.Idle, Modifier.graphicsLayer { alpha = orbAlpha.value })
            Text(
                WelcomeModel.WELCOME_TITLE,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 28.dp).graphicsLayer { alpha = textAlpha.value }.semantics { heading() },
            )
            Text(
                WelcomeModel.WELCOME_LINE,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp).graphicsLayer { alpha = textAlpha.value },
            )
            Text(
                WelcomeModel.WELCOME_HINT,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 32.dp).graphicsLayer { alpha = textAlpha.value * 0.6f },
            )
        }
    }
}
