package dev.jarvis.assistant.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow

/**
 * The app bar for every screen. It sits flat on the page background (no tinted bar, no shadow) with a thin divider
 * underneath, uses only theme colours so it follows Light, Dark, System and custom themes, and uses the type scale so it
 * grows with the text size. The title is one line and ends with an ellipsis if it cannot fit; it is announced as a heading.
 *
 * It still wraps the Material [TopAppBar], so status-bar insets and behaviour are unchanged. [onBack] is null when there
 * is nowhere to go back to, which hides the back button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JarvisTopBar(
    title: String,
    isHome: Boolean,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier) {
        TopAppBar(
            title = {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    // The Home title is the wordmark, so it carries a little more weight than a screen title.
                    fontWeight = if (isHome) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
            },
            navigationIcon = {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            },
            actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = colors.background,
                scrolledContainerColor = colors.background,
                navigationIconContentColor = colors.onSurfaceVariant,
                titleContentColor = colors.onBackground,
                actionIconContentColor = colors.onSurfaceVariant,
            ),
        )
        HorizontalDivider(color = colors.outlineVariant)
    }
}
