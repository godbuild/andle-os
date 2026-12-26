package com.andle.feature.widgets

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andle.core.designsystem.components.AndleFilterChip
import com.andle.core.designsystem.components.AndleInfoNote
import com.andle.core.designsystem.components.AndlePillButton
import com.andle.core.designsystem.components.AndleIcons
import com.andle.core.designsystem.components.IconTile
import com.andle.core.designsystem.theme.AndleTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetPickerSheet(
    pageId: Long,
    columns: Int,
    onDismiss: () -> Unit,
    onWidgetAdded: () -> Unit = {},
    viewModel: WidgetPickerViewModel = hiltViewModel(),
) {
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val pendingConfig by viewModel.pendingConfig.collectAsStateWithLifecycle()
    val stackWidgetCount by viewModel.stackWidgetCount.collectAsStateWithLifecycle()
    var toStack by remember { mutableStateOf(false) }

    val configureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        viewModel.onConfigureResult(result.resultCode == Activity.RESULT_OK)
    }
    LaunchedEffect(pendingConfig) {
        val pending = pendingConfig ?: return@LaunchedEffect
        if (!viewModel.requestConfigureLaunch(pending.appWidgetId)) return@LaunchedEffect
        val launched = runCatching { configureLauncher.launch(pending.intent) }.isSuccess
        if (!launched) viewModel.onConfigureResult(false)
    }
    val dismiss = {
        viewModel.cancelPendingConfig()
        onDismiss()
    }

    ModalBottomSheet(
        onDismissRequest = dismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(text = "Add a widget", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (toStack) {
                    "The widget joins the Smart Stack on Page 1 and rotates with the other cards. $stackWidgetCount widget(s) in the stack."
                } else {
                    "Widgets come from installed apps and are hosted with Android's AppWidgetHost."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AndleFilterChip(
                    text = "Home page",
                    selected = !toStack,
                    onClick = { toStack = false },
                )
                AndleFilterChip(
                    text = "Smart Stack",
                    selected = toStack,
                    onClick = { toStack = true },
                )
            }
            Spacer(Modifier.height(10.dp))
            pendingConfig?.let { pending ->
                AndleInfoNote(text = "Finish configuring \"${pending.label}\" in the screen that just opened. The widget is added only when you confirm there.")
                Spacer(Modifier.height(8.dp))
            }
            message?.let { text ->
                AndleInfoNote(text = text)
                Spacer(Modifier.height(8.dp))
            }
            if (providers.isEmpty()) {
                AndleInfoNote(
                    text = "No widget providers were found. Install an app that offers home screen widgets, then reopen this list.",
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    items(providers, key = { it.providerKey }) { provider ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.addWidget(
                                        providerKey = provider.providerKey,
                                        target = if (toStack) WidgetPickTarget.SmartStack else WidgetPickTarget.HomePage(pageId),
                                        columns = columns,
                                        onAdded = onWidgetAdded,
                                    )
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconTile(icon = AndleIcons.Widgets, tint = AndleTheme.colors.palette.primary)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = provider.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "${provider.packageName} · min ${provider.minWidthDp}×${provider.minHeightDp} dp" +
                                        if (provider.requiresConfiguration) " · opens setup" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add ${provider.label}",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            AndlePillButton(text = "Done", onClick = dismiss, modifier = Modifier.fillMaxWidth())
        }
    }
}
