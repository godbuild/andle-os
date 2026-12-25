package com.andle.feature.notifications

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andle.core.designsystem.components.AndleCircleIconButton
import com.andle.core.designsystem.components.AndleIcons
import com.andle.core.designsystem.components.AndleInfoNote
import com.andle.core.designsystem.theme.AndleTheme
import com.andle.platform.model.SystemStatus
import com.andle.feature.widgets.formatClockTime
import kotlin.math.roundToInt

/**
 * Andle Control Centre, inspired by the grouped tiles and tall sliders of a modern phone control
 * centre but drawn entirely with Andle's palette, shapes and type.
 */
@Composable
fun ControlCentrePanel(
    notificationCount: Int,
    onOpenNotifications: () -> Unit,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ControlCentreViewModel = hiltViewModel(),
) {
    val current by viewModel.status.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val colors = AndleTheme.colors
    val context = LocalContext.current

    LaunchedEffect(Unit) { viewModel.refreshPermissions() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.background.copy(alpha = 0.98f))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
            .padding(top = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Control Centre",
                    style = MaterialTheme.typography.headlineSmall,
                    color = scheme.onBackground,
                )
                Text(
                    text = "${formatClockTime(current.timeMillis, DateFormat.is24HourFormat(context))} · ${colors.palette.name}",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            AndleCircleIconButton(
                icon = AndleIcons.Bell,
                contentDescription = if (notificationCount > 0) "Open Notification Centre, $notificationCount notifications" else "Open Notification Centre",
                onClick = onOpenNotifications,
                containerColor = scheme.surfaceContainerHigh,
                iconTint = scheme.onSurface,
            )
            Spacer(Modifier.width(8.dp))
            AndleCircleIconButton(
                icon = Icons.Rounded.Settings,
                contentDescription = "Open Andle settings",
                onClick = onOpenSettings,
                containerColor = scheme.surfaceContainerHigh,
                iconTint = scheme.onSurface,
            )
            Spacer(Modifier.width(8.dp))
            AndleCircleIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "Close Control Centre",
                onClick = onClose,
                containerColor = scheme.surfaceContainerHigh,
                iconTint = scheme.onSurface,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().height(212.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Connectivity cluster
            Column(
                modifier = Modifier
                    .weight(1.08f)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(30.dp))
                    .background(scheme.surfaceContainerHigh)
                    .padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ConnectivityToggle(
                        icon = AndleIcons.Wifi,
                        label = "Wi-Fi",
                        active = current.wifiConnected,
                        activeLabel = "Connected",
                        modifier = Modifier.weight(1f),
                        onClick = viewModel::openInternetPanel,
                    )
                    ConnectivityToggle(
                        icon = AndleIcons.Bluetooth,
                        label = "Bluetooth",
                        active = current.bluetoothEnabled,
                        activeLabel = "On",
                        modifier = Modifier.weight(1f),
                        onClick = viewModel::openBluetoothSettings,
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ConnectivityToggle(
                        icon = AndleIcons.CellularSignal,
                        label = "Mobile",
                        active = current.mobileSignalLevel != null,
                        activeLabel = current.mobileSignalLevel?.let { "Signal $it/4" } ?: "Off",
                        modifier = Modifier.weight(1f),
                        onClick = viewModel::openMobileSettings,
                    )
                    ConnectivityToggle(
                        icon = AndleIcons.Plane,
                        label = "Airplane",
                        active = current.airplaneMode,
                        activeLabel = "On",
                        modifier = Modifier.weight(1f),
                        onClick = viewModel::openAirplaneSettings,
                    )
                }
            }

            // Brightness
            VerticalSliderTile(
                icon = AndleIcons.Sun,
                label = "Brightness",
                valueText = "${(current.brightness * 100 / 255).coerceIn(0, 100)}%",
                value = current.brightness / 255f,
                enabled = permissions.hasWriteSettings,
                onValueChange = { fraction -> viewModel.setBrightness((fraction * 255).roundToInt()) },
                hint = if (permissions.hasWriteSettings) null else "Allow Modify system settings",
                onHintClick = viewModel::openWriteSettings,
                modifier = Modifier.weight(1f).fillMaxSize(),
                accent = colors.palette.accent,
            )

            // Volume
            VerticalSliderTile(
                icon = if (current.muted) AndleIcons.Volume else AndleIcons.Volume,
                label = "Volume",
                valueText = if (current.muted) "Muted" else "${current.volumeLevel * 100 / current.volumeMax.coerceAtLeast(1)}%",
                value = current.volumeLevel / current.volumeMax.coerceAtLeast(1).toFloat(),
                enabled = true,
                onValueChange = { fraction ->
                    viewModel.setVolume((fraction * current.volumeMax).roundToInt())
                    if (current.muted && fraction > 0.02f) viewModel.setMuted(false)
                },
                modifier = Modifier.weight(1f).fillMaxSize(),
                accent = colors.palette.primary,
            )
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickToggleTile(
                icon = AndleIcons.Rotate,
                label = "Auto-rotate",
                active = current.autoRotate,
                modifier = Modifier.weight(1f),
                onClick = { viewModel.setAutoRotate(!current.autoRotate) },
            )
            QuickToggleTile(
                icon = AndleIcons.Volume,
                label = if (current.muted) "Sound off" else "Sound on",
                active = !current.muted,
                modifier = Modifier.weight(1f),
                onClick = { viewModel.setMuted(!current.muted) },
            )
            QuickToggleTile(
                icon = AndleIcons.Hotspot,
                label = "Hotspot",
                active = false,
                modifier = Modifier.weight(1f),
                onClick = viewModel::openTetherSettings,
            )
        }

        BatteryCard(
            status = current,
            onOpenBatterySaver = viewModel::openBatterySaverSettings,
        )

        message?.let { text -> AndleInfoNote(text = text) }

        AndleInfoNote(
            text = "Brightness, volume, mute and auto-rotate change the real device; brightness also follows changes made outside Andle. Wi-Fi, Bluetooth, mobile data and airplane mode open Android's own panels because apps cannot toggle them.",
        )

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FooterTile(
                icon = AndleIcons.Bell,
                label = if (notificationCount > 0) "Notifications ($notificationCount)" else "Notification Centre",
                modifier = Modifier.weight(1f),
                onClick = onOpenNotifications,
            )
            FooterTile(
                icon = Icons.Rounded.Settings,
                label = "Andle settings",
                modifier = Modifier.weight(1f),
                onClick = onOpenSettings,
            )
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun ConnectivityToggle(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClickLabel = "Open $label", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "$label, ${if (active) activeLabel else "off"}" }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(CircleShape)
                .background(if (active) scheme.primary else scheme.surfaceContainerLowest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) scheme.onPrimary else scheme.onSurfaceVariant,
                modifier = Modifier.size(23.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurface,
            maxLines = 1,
        )
        Text(
            text = if (active) activeLabel else "Off",
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun QuickToggleTile(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val container = if (active) scheme.primaryContainer else scheme.surfaceContainerHigh
    val content = if (active) scheme.onPrimaryContainer else scheme.onSurface
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(container)
            .clickable(role = Role.Switch, onClickLabel = label, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "$label, ${if (active) "on" else "off"}" }
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = content,
            maxLines = 1,
        )
    }
}

@Composable
private fun VerticalSliderTile(
    icon: ImageVector,
    label: String,
    valueText: String,
    value: Float,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    onHintClick: (() -> Unit)? = null,
    accent: Color = MaterialTheme.colorScheme.primary,
) {
    val scheme = MaterialTheme.colorScheme
    val fraction = value.coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(30.dp))
            .background(scheme.surfaceContainerHigh)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val height = size.height.toFloat()
                    if (height <= 0f) return@awaitEachGesture
                    fun apply(y: Float) {
                        onValueChange((1f - (y / height)).coerceIn(0f, 1f))
                    }
                    val down = awaitFirstDown()
                    apply(down.position.y)
                    down.consume()
                    drag(down.id) { change ->
                        apply(change.position.y)
                        change.consume()
                    }
                }
            }
            .semantics {
                contentDescription = "$label, $valueText${if (enabled) "" else ", unavailable"}"
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                if (enabled) {
                    setProgress { target -> onValueChange(target); true }
                }
            },
    ) {
        // Fill rises from the bottom with a translucent accent and a crisp top edge.
        Canvas(modifier = Modifier.matchParentSize()) {
            val fillHeight = size.height * fraction
            if (fillHeight > 0f) {
                drawRect(
                    color = accent.copy(alpha = 0.34f),
                    topLeft = Offset(0f, size.height - fillHeight),
                    size = Size(size.width, fillHeight),
                )
                val edge = 3.dp.toPx()
                val top = (size.height - fillHeight).coerceAtLeast(0f)
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(0f, top.coerceAtMost(size.height - edge)),
                    size = Size(size.width, edge),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(edge / 2f, edge / 2f),
                )
            }
        }
        Column(
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = scheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            if (hint != null && onHintClick != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(role = Role.Button, onClick = onHintClick)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun BatteryCard(
    status: SystemStatus,
    onOpenBatterySaver: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = AndleTheme.colors
    val level = status.batteryLevel.coerceIn(0, 100)
    val ringColor = when {
        status.isCharging -> Color(0xFF2BA36A)
        level <= SystemStatus.LOW_BATTERY_THRESHOLD -> scheme.error
        else -> colors.palette.primary
    }
    val statusLine = buildString {
        append("${status.batteryLevel.coerceIn(0, 100)}%")
        when {
            status.isCharging -> append(" · Charging")
            status.plugged -> append(" · Plugged in")
            else -> append(" · Not charging")
        }
        if (status.powerSaveMode) append(" · Power saving on")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(scheme.surfaceContainerHigh)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(64.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val stroke = 6.dp.toPx()
                val inset = stroke / 2f
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(
                    color = ringColor.copy(alpha = 0.18f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * level / 100f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (status.isCharging) {
                    Icon(
                        imageVector = AndleIcons.Bolt,
                        contentDescription = "Charging",
                        tint = ringColor,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    text = "$level",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = scheme.onSurface,
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = "Battery",
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
            )
            Text(
                text = statusLine,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            if (status.powerSaveMode) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = AndleIcons.Leaf,
                        contentDescription = null,
                        tint = ringColor,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Power-saving mode is on",
                        style = MaterialTheme.typography.labelSmall,
                        color = ringColor,
                    )
                }
            }
            if (status.lowBattery) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Low battery — charge soon",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = scheme.error,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = "Saver",
            style = MaterialTheme.typography.labelLarge,
            color = scheme.primary,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable(role = Role.Button, onClickLabel = "Open battery saver settings", onClick = onOpenBatterySaver)
                .border(1.dp, scheme.outlineVariant, RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun FooterTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(scheme.primaryContainer)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = scheme.onPrimaryContainer,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = scheme.onPrimaryContainer,
            maxLines = 1,
        )
    }
}
