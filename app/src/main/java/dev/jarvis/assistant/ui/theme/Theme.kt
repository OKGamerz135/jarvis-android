package dev.jarvis.assistant.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import dev.jarvis.assistant.R
import dev.jarvis.assistant.settings.TextScalePolicy
import dev.jarvis.assistant.settings.TextSize

/**
 * The app theme. D-1 follows the Android system setting exactly as before (nothing is stored and there is no mode
 * setting); [darkTheme] exists so D-2 can pass a user's choice without changing any call site.
 * [theme] (D-5b) is an optional resolved theme; null keeps the shipped JARVIS palette, so existing call sites are unchanged.
 *
 * The base background is read from the XML resources, where it is defined once. Both variants are plain (not night
 * qualified) resources, so either can be read regardless of the system setting.
 */
@Composable
fun JarvisTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    theme: ResolvedTheme? = null,
    content: @Composable () -> Unit,
) {
    val background = colorResource(if (darkTheme) R.color.jarvis_background_dark else R.color.jarvis_background_light).toArgb()
    // theme == null is the path that has always been used: the shipped JARVIS palette with the XML background.
    val colorScheme = remember(darkTheme, background, theme) {
        val roles = theme?.variant(darkTheme)?.roles
            ?: if (darkTheme) JarvisPalettes.dark(background) else JarvisPalettes.light(background)
        roles.toColorScheme(darkTheme)
    }
    val tokens = remember { JarvisTokens() }
    // D-5e: the text-size step combined with the phone's own font scale; 1.0 for the default, which keeps Material's scale as is.
    val textFactor = TextScalePolicy.appliedFactor(theme?.textSize ?: TextSize.Default, LocalDensity.current.fontScale)
    val typography = remember(textFactor) { jarvisTypography(family = JarvisFonts.family, factor = textFactor) }
    // Only a non-default theme carries its own chat colours; for JARVIS the chat reads them from the colour scheme as before.
    val chatPalette = theme?.variant(darkTheme)?.chat
    CompositionLocalProvider(LocalJarvisTokens provides tokens, LocalChatPalette provides chatPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}
