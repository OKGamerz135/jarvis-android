package dev.jarvis.assistant.ui.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import dev.jarvis.assistant.ui.glass.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dev.jarvis.assistant.R
import dev.jarvis.assistant.settings.AliasState
import dev.jarvis.assistant.settings.AppIcon
import dev.jarvis.assistant.settings.AppIconModel
import dev.jarvis.assistant.settings.CustomIconModel
import dev.jarvis.assistant.ui.components.CardSize
import dev.jarvis.assistant.ui.components.JarvisCard

private fun component(context: Context, icon: AppIcon) = ComponentName(context, "dev.jarvis.assistant.${icon.aliasName}")

private fun read(context: Context): Map<AppIcon, AliasState> = AppIcon.entries.associateWith { icon ->
    when (context.packageManager.getComponentEnabledSetting(component(context, icon))) {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> AliasState.Enabled
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> AliasState.Disabled
        else -> AliasState.Default
    }
}

private fun drawableOf(icon: AppIcon): Int = when (icon) {
    AppIcon.J -> R.drawable.icon_j
    AppIcon.Orbit -> R.drawable.icon_orbit
    AppIcon.Halo -> R.drawable.icon_halo
    AppIcon.Facet -> R.drawable.icon_facet
    AppIcon.Streak -> R.drawable.icon_streak
    AppIcon.Loop -> R.drawable.icon_loop
    AppIcon.Node -> R.drawable.icon_node
}

/**
 * Settings -> App icon. Seven icons that ship with JARVIS; tapping one switches the launcher icon. Nothing is stored by
 * JARVIS, and no permission is needed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppIconCard() {
    val context = LocalContext.current
    var current by remember { mutableStateOf(AppIconModel.current(read(context))) }
    var failed by remember { mutableStateOf(false) }
    var customNote by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    // The system photo picker: no storage permission. The chosen picture is only used to build the shortcut.
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) { requestCustomIcon(context, uri) }
                customNote = when (result) {
                    CustomIconResult.Asked -> CustomIconModel.ASKED
                    CustomIconResult.Unsupported -> CustomIconModel.UNSUPPORTED
                    CustomIconResult.Unreadable -> CustomIconModel.UNREADABLE
                }
            }
        }
    }
    JarvisCard(size = CardSize.Compact) {
        Text("App icon", style = MaterialTheme.typography.titleMedium)
        Text(AppIconModel.HINT, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppIcon.entries.forEach { icon ->
                val isCurrent = icon == current
                Column(
                    Modifier
                        .clickable(role = Role.RadioButton) {
                            if (icon != current) {
                                failed = try {
                                    AppIconModel.plan(icon).forEach { (item, on) ->
                                        context.packageManager.setComponentEnabledSetting(
                                            component(context, item),
                                            if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                                            PackageManager.DONT_KILL_APP,
                                        )
                                    }
                                    current = AppIconModel.current(read(context))
                                    false
                                } catch (_: Exception) {
                                    current = AppIconModel.current(read(context))
                                    true
                                }
                            }
                        }
                        .semantics { contentDescription = "${icon.label} icon"; selected = isCurrent },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(if (isCurrent) 3.dp else 1.dp, if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.padding(4.dp),
                    ) {
                        Image(painterResource(drawableOf(icon)), contentDescription = null, modifier = Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)))
                    }
                    Text(icon.label, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        OutlinedButton(
            onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            modifier = Modifier.padding(top = 8.dp),
        ) { Text("Add custom icon to home screen") }
        Text(CustomIconModel.RESTRICTION_NOTE, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        customNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (failed) Text("Couldn't change the icon. Nothing was changed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}
