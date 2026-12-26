package com.andle.feature.sidedock

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andle.core.common.model.DockSide
import com.andle.core.common.model.InstalledApp
import com.andle.core.designsystem.components.AndleBadge
import com.andle.core.designsystem.components.AndleCard
import com.andle.core.designsystem.components.AndleChoiceField
import com.andle.core.designsystem.components.AndleDivider
import com.andle.core.designsystem.components.AndleIcons
import com.andle.core.designsystem.components.AndleInfoNote
import com.andle.core.designsystem.components.AndlePillButton
import com.andle.core.designsystem.components.AndleSliderRow
import com.andle.core.designsystem.components.AndleSwitchRow
import com.andle.core.designsystem.components.IconTile
import com.andle.core.designsystem.theme.AndleTheme
import kotlin.math.roundToInt

@Composable
fun SideDockSettingsSection(
    modifier: Modifier = Modifier,
    viewModel: SideDockViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showPicker by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scheme = MaterialTheme.colorScheme
    val colors = AndleTheme.colors

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AndleCard(containerColor = if (state.overlayAllowed) scheme.surfaceContainerLow else scheme.errorContainer.copy(alpha = 0.4f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(icon = AndleIcons.Sidebar, tint = if (state.overlayAllowed) scheme.primary else scheme.error)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Floating Side Dock",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = when {
                            !state.overlayAllowed -> "Overlay access is required"
                            state.running -> "Handle is active over other apps"
                            state.prefs.sideDockEnabled -> "Waiting for overlay access"
                            else -> "Turned off"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                AndleBadge(
                    text = if (state.overlayAllowed) "Allowed" else "Needs access",
                    containerColor = if (state.overlayAllowed) scheme.primary else scheme.error,
                    contentColor = if (state.overlayAllowed) scheme.onPrimary else scheme.onError,
                )
            }
            if (!state.overlayAllowed) {
                Spacer(Modifier.padding(top = 10.dp))
                AndlePillButton(
                    text = "Grant display-over-other-apps access",
                    onClick = viewModel::openOverlaySettings,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        state.message?.let { text ->
            AndleInfoNote(text = text)
            Text(
                text = "Dismiss",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { viewModel.consumeMessage() }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }

        AndleCard {
            AndleSwitchRow(
                title = "Enable Side Dock",
                subtitle = "A slim handle on the screen edge opens your shortcuts from any app.",
                checked = state.prefs.sideDockEnabled,
                onCheckedChange = viewModel::setEnabled,
                icon = AndleIcons.Sidebar,
            )
            AndleDivider()
            AndleChoiceField(
                title = "Dock position",
                options = listOf("Left edge", "Right edge"),
                selectedIndex = if (DockSide.fromKey(state.prefs.sideDockSide) == DockSide.LEFT) 0 else 1,
                onSelect = { viewModel.setSide(if (it == 0) DockSide.LEFT else DockSide.RIGHT) },
                subtitle = "Only one edge is active at a time.",
            )
            AndleSliderRow(
                title = "Dock opacity",
                valueText = "${state.prefs.sideDockOpacity}%",
                value = state.prefs.sideDockOpacity.toFloat(),
                valueRange = 30f..100f,
                onValueChange = { viewModel.setOpacity(it.roundToInt()) },
            )
            AndleSliderRow(
                title = "Dock width",
                valueText = "${state.prefs.sideDockWidthDp} dp",
                value = state.prefs.sideDockWidthDp.toFloat(),
                valueRange = 48f..88f,
                onValueChange = { viewModel.setWidth(it.roundToInt()) },
            )
            AndleSliderRow(
                title = "Handle length",
                valueText = "${state.prefs.sideDockHandleHeightDp} dp",
                value = state.prefs.sideDockHandleHeightDp.toFloat(),
                valueRange = 32f..112f,
                onValueChange = { viewModel.setHandleHeight(it.roundToInt()) },
            )
            AndleSliderRow(
                title = "Handle thickness",
                valueText = "${state.prefs.sideDockHandleWidthDp} dp",
                value = state.prefs.sideDockHandleWidthDp.toFloat(),
                valueRange = 4f..20f,
                onValueChange = { viewModel.setHandleWidth(it.roundToInt()) },
            )
            AndleSliderRow(
                title = "Edge tap area",
                valueText = "${state.prefs.sideDockEdgeSensitivity} dp",
                value = state.prefs.sideDockEdgeSensitivity.toFloat(),
                valueRange = 8f..48f,
                onValueChange = { viewModel.setEdgeSensitivity(it.roundToInt()) },
                subtitle = "How far from the edge a tap still reaches the handle.",
            )
            AndleDivider()
            AndleSwitchRow(
                title = "Show handle",
                subtitle = "When hidden, the edge strip stays invisible but tappable.",
                checked = state.prefs.sideDockHandleVisible,
                onCheckedChange = viewModel::setHandleVisible,
            )
            AndleSwitchRow(
                title = "Auto-dim handle",
                subtitle = "Keeps the handle subtle until you tap it.",
                checked = state.prefs.sideDockAutoHide,
                onCheckedChange = viewModel::setAutoHide,
            )
        }

        AndleCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Shortcuts",
                        style = MaterialTheme.typography.titleLarge,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = "${state.shortcuts.size} of ${com.andle.core.common.sidedock.SideDockRules.MAX_APPS} apps pinned",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                AndlePillButton(
                    text = if (state.shortcuts.size >= com.andle.core.common.sidedock.SideDockRules.MAX_APPS) "Full" else "Add app",
                    onClick = { showPicker = true },
                    enabled = state.shortcuts.size < com.andle.core.common.sidedock.SideDockRules.MAX_APPS,
                    icon = Icons.Rounded.Add,
                )
            }
            Spacer(Modifier.height(10.dp))
            SideDockPreview(
                apps = state.shortcuts,
                side = DockSide.fromKey(state.prefs.sideDockSide),
                opacity = state.prefs.sideDockOpacity,
            )
            Spacer(Modifier.height(8.dp))
            if (state.shortcuts.isEmpty()) {
                Text(
                    text = "No shortcuts yet. Add up to ${com.andle.core.common.sidedock.SideDockRules.MAX_APPS} apps to the dock; four are visible at once and the rest scroll inside the same panel.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            state.shortcuts.forEachIndexed { index, app ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(scheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = app.label.take(1).uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSecondaryContainer,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = app.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = app.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { viewModel.moveShortcut(index, -1) }, enabled = index > 0, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move ${app.label} up", tint = scheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { viewModel.moveShortcut(index, 1) }, enabled = index < state.shortcuts.lastIndex, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move ${app.label} down", tint = scheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { viewModel.removeShortcut(app.appKey) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Remove ${app.label}", tint = scheme.error)
                    }
                }
            }
        }

        AndleInfoNote(
            text = "The handle uses Android's \"Display over other apps\" overlay — never Accessibility Services. Tap outside the dock or launch a shortcut to close it. The outside-tap layer is not focusable, so it never takes the keyboard and Android's Back gesture still belongs to the app underneath. If Android removes overlay access, the dock turns off automatically; it also stops when Andle is no longer the default Home app so it can never linger beside another launcher's overlays. Andle does not disable other apps' overlays — if a floating bar from another launcher is still visible, turn it off in that app or revoke its overlay access in Android settings.",
        )
        Spacer(Modifier.padding(bottom = 4.dp, end = 4.dp))
        Text(
            text = "Dock colors follow the ${colors.palette.name} palette.",
            style = MaterialTheme.typography.labelSmall,
            color = scheme.outline,
            textAlign = TextAlign.Start,
        )
    }

    if (showPicker) {
        SideDockAppPicker(
            apps = state.apps.filter { app -> state.shortcuts.none { it.appKey == app.appKey } },
            onPick = { app ->
                viewModel.addShortcut(app.appKey)
                showPicker = false
            },
            onDismiss = { showPicker = false },
        )
    }
}

/**
 * Live preview of the Side Dock: the panel always keeps its five-slot height (four visible apps
 * plus the plus button in the fifth slot) and scrolls internally when more apps are pinned.
 */
@Composable
private fun SideDockPreview(
    apps: List<InstalledApp>,
    side: DockSide,
    opacity: Int,
) {
    val scheme = MaterialTheme.colorScheme
    val rules = com.andle.core.common.sidedock.SideDockRules
    val plusSlot = rules.plusSlot(apps.size)
    val slotCount = rules.slotCount(apps.size)
    val visibleSlots = rules.VISIBLE_SLOTS
    val scrollState = androidx.compose.foundation.rememberScrollState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(scheme.surfaceContainerHighest)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "Live preview",
                style = MaterialTheme.typography.titleSmall,
                color = scheme.onSurface,
            )
            Text(
                text = if (plusSlot >= 0) {
                    "Plus button in slot ${plusSlot + 1} · ${apps.size} of ${rules.MAX_APPS} apps"
                } else {
                    "Full · plus button hidden until an app is removed"
                },
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Text(
                text = if (slotCount > visibleSlots) {
                    "Dock size stays fixed; ${slotCount - visibleSlots} more slot(s) scroll inside."
                } else {
                    "Dock size stays fixed at five slots."
                },
                style = MaterialTheme.typography.labelSmall,
                color = scheme.outline,
            )
        }
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .width((64 + 8).dp)
                .height((5 * 46 + 20).dp)
                .clip(RoundedCornerShape(26.dp))
                .background(scheme.surfaceContainerLow),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                apps.forEachIndexed { index, app ->
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(scheme.primary.copy(alpha = opacity / 100f * 0.9f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = app.label.take(1).uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onPrimary,
                        )
                    }
                    if (index == 3 && apps.size > 4) {
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .height(2.dp)
                                .clip(RoundedCornerShape(1.dp))
                                .background(scheme.outlineVariant),
                        )
                    }
                }
                if (plusSlot >= 0) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(scheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Plus button slot",
                            tint = scheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SideDockAppPicker(
    apps: List<InstalledApp>,
    onPick: (InstalledApp) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text(
                text = "Add a shortcut",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Choose an app to show in the Side Dock.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.padding(top = 8.dp))
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(apps, key = { it.appKey }) { app ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onPick(app) }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = app.label.take(1).uppercase(),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = app.category.displayName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.Rounded.Add, contentDescription = "Add ${app.label}", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
