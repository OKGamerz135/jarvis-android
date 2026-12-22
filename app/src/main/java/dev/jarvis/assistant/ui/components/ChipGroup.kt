package dev.jarvis.assistant.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Done
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.jarvis.assistant.ui.glass.glassInteractive
import dev.jarvis.assistant.ui.theme.JarvisTokens

/** A pick-one row of chips. Whole chips wrap onto the next line when the window is narrow or the font is large. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChipGroup(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val spacing = JarvisTokens.current.spacing
    FlowRow(
        modifier = modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        options.forEach { option ->
            // The chip is 32 dp tall inside a 48 dp touch area; the glass is drawn on the 32 dp so no grey block shows around it.
            // No blue fill and no outline: a picked chip is simply a brighter piece of glass.
            val ink = MaterialTheme.colorScheme.onSurface
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                enabled = enabled,
                label = { Text(label(option)) },
                // A tick as well as the brighter glass, so a picked chip is not told apart by brightness alone.
                leadingIcon = if (option == selected) {
                    { Icon(Icons.Filled.Done, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                } else null,
                modifier = Modifier.glassInteractive(JarvisTokens.current.shapes.small, pressScale = 0.02f, visualHeight = 32.dp),
                shape = JarvisTokens.current.shapes.small,
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = Color.Transparent,
                    selectedContainerColor = ink.copy(alpha = 0.20f),
                    labelColor = ink,
                    selectedLabelColor = ink,
                ),
                border = null,
            )
        }
    }
}
