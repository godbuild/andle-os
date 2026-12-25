package com.andle.feature.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andle.core.common.model.SmartStackStyle
import com.andle.core.data.prefs.AndlePreferences
import com.andle.core.designsystem.components.AndleCard
import com.andle.core.designsystem.components.AndleCircleIconButton
import com.andle.core.designsystem.components.AndleIcons
import com.andle.core.designsystem.components.AndleInfoNote
import com.andle.core.designsystem.components.AndlePillButton
import com.andle.core.designsystem.theme.AndleTheme
import com.andle.feature.widgets.formatClockDate
import com.andle.feature.widgets.formatClockTime
import com.andle.platform.model.AndleNotification
import com.andle.platform.model.NotificationAction
import com.andle.platform.model.SystemStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private data class QuickTile(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val active: Boolean,
    val onClick: () -> Unit,
)

@Composable
fun NotificationShadePanel(
    status: SystemStatus,
    prefs: AndlePreferences,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NotificationsViewModel = hiltViewModel(),
) {
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val colors = AndleTheme.colors

    LaunchedEffect(Unit) { viewModel.refreshPermissions() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.97f))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
            .padding(top = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = formatClockTime(status.timeMillis, android.text.format.DateFormat.is24HourFormat(androidx.compose.ui.platform.LocalContext.current)),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = formatClockDate(status.timeMillis),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AndleCircleIconButton(
                icon = Icons.Rounded.Settings,
                contentDescription = "Open Andle settings",
                onClick = onOpenSettings,
            )
        }

        val tiles = buildQuickTiles(status, viewModel)
        val ordered = prefs.quickSettingsOrder.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val lookup = tiles.associateBy { it.key }
        val visibleTiles = ordered.mapNotNull { lookup[it] }.ifEmpty { tiles }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            visibleTiles.chunked(4).forEach { rowTiles ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowTiles.forEach { tile ->
                        QuickTileButton(tile = tile, modifier = Modifier.weight(1f))
                    }
                    repeat(4 - rowTiles.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        AndleCard(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = AndleIcons.Sun,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Brightness",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (permissions.hasWriteSettings) {
                            "${(status.brightness * 100 / 255).coerceIn(0, 100)}%"
                        } else {
                            "Modify system settings permission needed"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!permissions.hasWriteSettings) {
                    Text(
                        text = "Allow",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { viewModel.openWriteSettings() }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
            Slider(
                value = status.brightness.toFloat().coerceIn(0f, 255f),
                onValueChange = { viewModel.setBrightness(it.roundToInt()) },
                valueRange = 0f..255f,
                enabled = permissions.hasWriteSettings,
                modifier = Modifier.fillMaxWidth().height(36.dp),
            )
        }

        message?.let { text ->
            AndleInfoNote(text = text)
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Notifications",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            if (permissions.hasNotificationAccess && notifications.any { it.isClearable }) {
                Text(
                    text = "Clear all",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { viewModel.clearAll() }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        when {
            !permissions.hasNotificationAccess -> {
                AndleCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Text(
                        text = "Notification access is off",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Android only lets Andle list and dismiss notifications after you grant notification access. Andle never stores notification contents.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    AndlePillButton(text = "Allow notification access", onClick = { viewModel.openNotificationAccess() })
                }
            }
            notifications.isEmpty() -> {
                AndleCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Text(
                        text = "You're all caught up",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "New notifications will appear here as they arrive.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            else -> {
                groupNotifications(notifications, prefs.notificationGrouping).forEach { group ->
                    NotificationGroupCard(
                        group = group,
                        onDismiss = viewModel::dismiss,
                        onAction = viewModel::sendAction,
                    )
                }
            }
        }

        if (prefs.notificationHistory && permissions.hasNotificationAccess && history.isNotEmpty()) {
            AndleCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Dismissed earlier",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "Clear",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { viewModel.clearHistory() }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                history.take(6).forEach { item ->
                    Text(
                        text = "${item.appLabel} · ${item.title}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
                Text(
                    text = "History stays in memory for this session only.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        AndleInfoNote(
            text = "Andle shows notifications through Android's NotificationListenerService with your permission. Android's own shade remains the system panel; swipe down from the very top of any app to open it.",
        )
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun QuickTileButton(tile: QuickTile, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable { tile.onClick() }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(if (tile.active) scheme.primary else scheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = tile.icon,
                contentDescription = tile.label,
                tint = if (tile.active) scheme.onPrimary else scheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = tile.label,
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NotificationGroupCard(
    group: List<AndleNotification>,
    onDismiss: (String) -> Unit,
    onAction: (NotificationAction) -> Unit,
) {
    val first = group.first()
    var expanded by remember(first.key) { mutableStateOf(false) }
    AndleCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppBadge(label = first.appLabel)
            Spacer(Modifier.width(10.dp))
            Text(
                text = first.appLabel,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (group.size > 1) {
                Text(
                    text = if (expanded) "Show less" else "${group.size} notifications",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { expanded = !expanded }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        val visible = if (expanded || group.size == 1) group else group.take(1)
        visible.forEach { item ->
            NotificationRow(item = item, onDismiss = onDismiss, onAction = onAction)
        }
        if (!expanded && group.size > 2) {
            Text(
                text = "+${group.size - 1} more",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { expanded = true }
                    .padding(horizontal = 4.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun NotificationRow(
    item: AndleNotification,
    onDismiss: (String) -> Unit,
    onAction: (NotificationAction) -> Unit,
) {
    var textExpanded by remember(item.key) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val body = if (textExpanded && !item.bigText.isNullOrBlank()) item.bigText.orEmpty() else item.text
                if (body.isNotBlank()) {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (textExpanded) 12 else 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !item.bigText.isNullOrBlank()) { textExpanded = !textExpanded },
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(item.timestamp)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
                if (item.isClearable) {
                    IconButton(onClick = { onDismiss(item.key) }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss notification",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else {
                    Text(
                        text = if (item.isOngoing) "Ongoing" else "Pinned",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        if (item.actions.isNotEmpty()) {
            Row(
                modifier = Modifier.padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item.actions.take(3).forEach { action ->
                    Text(
                        text = action.title.ifBlank { "Action" },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                            .clickable { onAction(action) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AppBadge(label: String) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label.take(1).uppercase(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

private fun buildQuickTiles(status: SystemStatus, viewModel: NotificationsViewModel): List<QuickTile> = listOf(
    QuickTile(
        key = "wifi",
        label = if (status.wifiConnected) "Wi-Fi on" else "Wi-Fi",
        icon = AndleIcons.Wifi,
        active = status.wifiConnected,
        onClick = viewModel::openInternetPanel,
    ),
    QuickTile(
        key = "bluetooth",
        label = if (status.bluetoothEnabled) "Bluetooth on" else "Bluetooth",
        icon = AndleIcons.Bluetooth,
        active = status.bluetoothEnabled,
        onClick = viewModel::openBluetoothSettings,
    ),
    QuickTile(
        key = "airplane",
        label = if (status.airplaneMode) "Airplane on" else "Airplane",
        icon = AndleIcons.Plane,
        active = status.airplaneMode,
        onClick = viewModel::openAirplaneSettings,
    ),
    QuickTile(
        key = "rotation",
        label = if (status.autoRotate) "Auto-rotate on" else "Auto-rotate",
        icon = AndleIcons.Rotate,
        active = status.autoRotate,
        onClick = { viewModel.setAutoRotate(!status.autoRotate) },
    ),
    QuickTile(
        key = "sound",
        label = "Sound",
        icon = AndleIcons.Volume,
        active = false,
        onClick = viewModel::openVolumePanel,
    ),
    QuickTile(
        key = "battery",
        label = "${status.batteryLevel}%",
        icon = AndleIcons.Battery,
        active = status.isCharging,
        onClick = viewModel::openBatterySettings,
    ),
    QuickTile(
        key = "mobile",
        label = "Mobile",
        icon = AndleIcons.CellularSignal,
        active = status.mobileSignalLevel != null && !status.airplaneMode,
        onClick = viewModel::openMobileSettings,
    ),
    QuickTile(
        key = "settings",
        label = "Settings",
        icon = Icons.Rounded.Settings,
        active = false,
        onClick = viewModel::openDeviceSettings,
    ),
)

private fun groupNotifications(list: List<AndleNotification>, grouping: Boolean): List<List<AndleNotification>> {
    if (!grouping) return list.map { listOf(it) }
    val withoutSummaries = list.filter { !it.isGroupSummary }
    val base = withoutSummaries.ifEmpty { list }
    return base
        .groupBy { it.groupKey ?: it.key }
        .values
        .map { group -> group.sortedByDescending { it.timestamp } }
        .sortedByDescending { it.first().timestamp }
}
