package com.andle.feature.home

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andle.core.data.prefs.AndlePreferences
import com.andle.core.designsystem.components.AndleIcons
import com.andle.core.designsystem.theme.AndleTheme
import com.andle.feature.widgets.formatClockTime
import com.andle.platform.model.SystemStatus

/**
 * Andle's own status bar drawn on the Home screen.
 *
 * Left: clock and the dedicated Notification Centre button (bell + unread badge).
 * Right: a button that opens the Control Centre, showing real connectivity indicators, the
 * power-saving leaf and the battery capsule (charging state, percentage inside the icon, red fill
 * and a low-battery hint at 15% or below).
 */
@Composable
fun HomeStatusBar(
    status: SystemStatus,
    prefs: AndlePreferences,
    modifier: Modifier = Modifier,
    notificationCount: Int = 0,
    onOpenNotifications: () -> Unit = {},
    onOpenControlCentre: () -> Unit = {},
) {
    val colors = AndleTheme.colors
    val context = LocalContext.current
    val is24Hour = remember { DateFormat.is24HourFormat(context) }
    val timeText = remember(status.timeMillis) { formatClockTime(status.timeMillis, is24Hour) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = timeText,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 1f), 6f),
            ),
            color = colors.onWallpaper,
        )
        Spacer(Modifier.width(10.dp))
        NotificationBellButton(
            count = notificationCount,
            onClick = onOpenNotifications,
        )
        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable(role = Role.Button, onClick = onOpenControlCentre)
                .semantics(mergeDescendants = true) {
                    contentDescription = buildString {
                        append("Control Centre. Battery ${status.batteryLevel} percent")
                        if (status.isCharging) append(", charging")
                        if (status.powerSaveMode) append(", power saving on")
                        if (status.lowBattery) append(", low battery")
                        if (status.wifiConnected) append(", Wi-Fi connected")
                        if (status.airplaneMode) append(", airplane mode")
                    }
                }
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (status.airplaneMode) {
                Icon(
                    imageVector = AndleIcons.Plane,
                    contentDescription = null,
                    tint = colors.onWallpaper,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
            } else {
                val mobileLevel = status.mobileSignalLevel
                if (mobileLevel != null) {
                    SignalBars(level = mobileLevel, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                }
            }
            if (status.wifiConnected) {
                Icon(
                    imageVector = AndleIcons.Wifi,
                    contentDescription = null,
                    tint = colors.onWallpaper,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
            }
            if (status.powerSaveMode) {
                Icon(
                    imageVector = AndleIcons.Leaf,
                    contentDescription = null,
                    tint = Color(0xFF9BE8B8),
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            BatteryCapsule(
                level = status.batteryLevel,
                charging = status.isCharging,
                showPercentage = prefs.batteryPercentage,
                lowBattery = status.lowBattery,
            )
        }
    }
}

@Composable
private fun NotificationBellButton(
    count: Int,
    onClick: () -> Unit,
) {
    val tint = AndleTheme.colors.onWallpaper
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = if (count > 0) "Open Notification Centre, $count notifications" else "Open Notification Centre"
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = AndleIcons.Bell,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(19.dp),
        )
        if (count > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .clip(RoundedCornerShape(50))
                    .background(scheme.primary)
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (count > 99) "99+" else "$count",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                    color = scheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun SignalBars(level: Int, modifier: Modifier = Modifier) {
    val tint = AndleTheme.colors.onWallpaper
    val clamped = level.coerceIn(0, 4)
    Canvas(modifier = modifier) {
        val barWidth = size.width * 0.17f
        val gap = size.width * 0.07f
        for (index in 0 until 4) {
            val barHeight = size.height * (0.32f + index * 0.22f)
            val left = index * (barWidth + gap)
            drawRoundRect(
                color = if (index < clamped) tint else tint.copy(alpha = 0.32f),
                topLeft = Offset(left, size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

@Composable
private fun BatteryCapsule(
    level: Int,
    charging: Boolean,
    showPercentage: Boolean,
    lowBattery: Boolean,
) {
    val colors = AndleTheme.colors
    val tint = colors.onWallpaper
    val clamped = level.coerceIn(0, 100)
    val fillColor = when {
        charging -> Color(0xFF9BE8B8)
        lowBattery -> Color(0xFFFF7A7A)
        else -> tint
    }
    // Text sits inside the capsule; switch ink color when the fill passes the midpoint.
    val ink = if (clamped >= 50) colors.palette.navy else Color.White
    val description = buildString {
        append("Battery $clamped%")
        if (charging) append(", charging")
        if (lowBattery) append(", low battery")
    }

    Box(
        modifier = Modifier
            .size(width = 46.dp, height = 20.dp)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.CenterStart,
    ) {
        Canvas(modifier = Modifier.size(width = 46.dp, height = 20.dp)) {
            val w = size.width
            val h = size.height
            val bodyWidth = w * 0.88f
            val top = h * 0.14f
            val bodyHeight = h * 0.72f
            val radius = bodyHeight * 0.32f
            drawRoundRect(
                color = if (lowBattery) Color(0xFFFF7A7A) else tint.copy(alpha = 0.92f),
                topLeft = Offset(0f, top),
                size = Size(bodyWidth, bodyHeight),
                cornerRadius = CornerRadius(radius, radius),
                style = Stroke(width = 1.4.dp.toPx()),
            )
            val inset = 2f * density
            val innerWidth = (bodyWidth - inset * 2f) * clamped / 100f
            if (innerWidth > 0f) {
                drawRoundRect(
                    color = fillColor,
                    topLeft = Offset(inset, top + inset),
                    size = Size(innerWidth, bodyHeight - inset * 2f),
                    cornerRadius = CornerRadius(radius * 0.6f, radius * 0.6f),
                )
            }
            drawRoundRect(
                color = tint.copy(alpha = 0.92f),
                topLeft = Offset(bodyWidth + w * 0.015f, h * 0.36f),
                size = Size(w * 0.09f, h * 0.28f),
                cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
            )
            if (charging) {
                // Small bolt drawn inside the capsule next to the percentage.
                val bx = inset + innerWidth + 4.dp.toPx()
                if (bx + 7.dp.toPx() < bodyWidth) {
                    val cy = h * 0.5f
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(bx + 3.2.dp.toPx(), cy - 5.dp.toPx())
                        lineTo(bx, cy + 0.6.dp.toPx())
                        lineTo(bx + 3.2.dp.toPx(), cy + 0.6.dp.toPx())
                        lineTo(bx + 1.6.dp.toPx(), cy + 5.dp.toPx())
                    }
                    drawPath(path, color = Color(0xFF0D3B22), style = Stroke(width = 1.6.dp.toPx()))
                }
            }
        }
        if (showPercentage) {
            Text(
                text = "$clamped",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = ink,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}
