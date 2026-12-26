package com.andle.feature.widgets

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andle.core.common.model.ClockStyle
import com.andle.core.designsystem.components.GlassCard
import com.andle.core.designsystem.theme.AndleTheme
import com.andle.platform.model.SystemStatus
import com.andle.platform.model.WeatherKind
import com.andle.platform.model.WeatherSnapshot
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

fun formatClockTime(millis: Long, is24Hour: Boolean, withSeconds: Boolean = false): String {
    val pattern = when {
        is24Hour -> if (withSeconds) "HH:mm:ss" else "HH:mm"
        else -> if (withSeconds) "h:mm:ss" else "h:mm"
    }
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(millis))
}

fun formatClockDate(millis: Long): String =
    SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(millis))

@Composable
fun ClockDateWidget(
    status: SystemStatus,
    style: ClockStyle,
    modifier: Modifier = Modifier,
    contentColor: Color = AndleTheme.colors.onWallpaper,
    shadowed: Boolean = true,
) {
    val context = LocalContext.current
    val is24Hour = remember { DateFormat.is24HourFormat(context) }
    val time = remember(status.timeMillis) { formatClockTime(status.timeMillis, is24Hour) }
    val date = remember(status.timeMillis) { formatClockDate(status.timeMillis) }
    val shadow = if (shadowed) Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 2f), 14f) else null
    if (style == ClockStyle.INLINE) {
        Row(modifier = modifier, verticalAlignment = Alignment.Bottom) {
            Text(
                text = time,
                style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold, shadow = shadow),
                color = contentColor,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = date,
                style = MaterialTheme.typography.titleMedium,
                color = contentColor.copy(alpha = 0.85f),
                modifier = Modifier.padding(bottom = 7.dp),
            )
        }
    } else {
        Column(modifier = modifier) {
            Text(
                text = time,
                style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold, shadow = shadow),
                color = contentColor,
            )
            Text(
                text = date,
                style = MaterialTheme.typography.titleMedium,
                color = contentColor.copy(alpha = 0.86f),
            )
        }
    }
}

@Composable
fun WeatherWidget(
    snapshot: WeatherSnapshot?,
    city: String,
    modifier: Modifier = Modifier,
    onSetCity: (() -> Unit)? = null,
) {
    val colors = AndleTheme.colors
    GlassCard(modifier = modifier, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
        if (snapshot == null || !snapshot.isValid) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(enabled = onSetCity != null) { onSetCity?.invoke() },
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = if (city.isBlank()) "Weather" else city,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onWallpaper,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (city.isBlank()) "Tap to set a city" else "Tap to update forecast",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onWallpaper.copy(alpha = 0.82f),
                    maxLines = 1,
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                WeatherGlyph(kind = snapshot.kind, tint = colors.onWallpaper, modifier = Modifier.size(30.dp))
                Column {
                    Text(
                        text = "${snapshot.temperatureC.roundToInt()}°",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.onWallpaper,
                    )
                    Text(
                        text = snapshot.city,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onWallpaper.copy(alpha = 0.86f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun WeatherGlyph(kind: WeatherKind, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.085f
        when (kind) {
            WeatherKind.CLEAR, WeatherKind.PARTLY_CLOUDY -> {
                val cx = if (kind == WeatherKind.CLEAR) w * 0.5f else w * 0.38f
                val cy = if (kind == WeatherKind.CLEAR) h * 0.5f else h * 0.4f
                drawCircle(tint, radius = w * 0.19f, center = Offset(cx, cy))
                for (i in 0 until 8) {
                    val angle = Math.toRadians((i * 45).toDouble())
                    val inner = w * 0.29f
                    val outer = w * 0.41f
                    drawLine(
                        color = tint,
                        start = Offset(cx + cos(angle).toFloat() * inner, cy + sin(angle).toFloat() * inner),
                        end = Offset(cx + cos(angle).toFloat() * outer, cy + sin(angle).toFloat() * outer),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
                if (kind == WeatherKind.PARTLY_CLOUDY) {
                    drawCloud(tint, Offset(w * 0.64f, h * 0.68f), w * 0.56f)
                }
            }
            WeatherKind.CLOUDY, WeatherKind.FOG -> drawCloud(tint, Offset(w * 0.5f, h * 0.5f), w * 0.86f)
            WeatherKind.RAIN -> {
                drawCloud(tint, Offset(w * 0.5f, h * 0.38f), w * 0.8f)
                for (i in 0 until 3) {
                    drawLine(
                        color = tint,
                        start = Offset(w * (0.3f + i * 0.2f), h * 0.68f),
                        end = Offset(w * (0.25f + i * 0.2f), h * 0.88f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
            }
            WeatherKind.SNOW -> {
                drawCloud(tint, Offset(w * 0.5f, h * 0.38f), w * 0.8f)
                for (i in 0 until 3) {
                    drawCircle(tint, radius = w * 0.055f, center = Offset(w * (0.3f + i * 0.2f), h * 0.78f))
                }
            }
            WeatherKind.STORM -> {
                drawCloud(tint, Offset(w * 0.5f, h * 0.36f), w * 0.8f)
                val bolt = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.52f, h * 0.6f)
                    lineTo(w * 0.4f, h * 0.78f)
                    lineTo(w * 0.52f, h * 0.78f)
                    lineTo(w * 0.46f, h * 0.96f)
                }
                drawPath(
                    bolt,
                    color = tint,
                    style = Stroke(stroke, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round),
                )
            }
            WeatherKind.UNKNOWN -> drawCircle(tint.copy(alpha = 0.5f), radius = w * 0.3f, center = Offset(w * 0.5f, h * 0.5f))
        }
    }
}

private fun DrawScope.drawCloud(color: Color, center: Offset, width: Float) {
    drawRoundRect(
        color = color,
        topLeft = Offset(center.x - width / 2f, center.y - width * 0.08f),
        size = Size(width, width * 0.42f),
        cornerRadius = CornerRadius(width * 0.21f),
    )
    drawCircle(color, radius = width * 0.2f, center = Offset(center.x - width * 0.15f, center.y - width * 0.04f))
    drawCircle(color, radius = width * 0.26f, center = Offset(center.x + width * 0.08f, center.y - width * 0.1f))
}

@Composable
fun CalendarWidget(
    todayMillis: Long,
    modifier: Modifier = Modifier,
    contentColor: Color = AndleTheme.colors.onWallpaper,
    compact: Boolean = false,
) {
    val calendar = remember(todayMillis) { Calendar.getInstance().apply { timeInMillis = todayMillis } }
    val year = calendar.get(Calendar.YEAR)
    val month = calendar.get(Calendar.MONTH)
    val today = calendar.get(Calendar.DAY_OF_MONTH)
    val monthStart = remember(year, month) { Calendar.getInstance().apply { set(year, month, 1) } }
    val firstWeekday = remember(year, month) { monthStart.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY }
    val daysInMonth = remember(year, month) { monthStart.getActualMaximum(Calendar.DAY_OF_MONTH) }
    val monthLabel = remember(year, month) { SimpleDateFormat("MMMM", Locale.getDefault()).format(monthStart.time) }
    val accent = AndleTheme.colors.palette.lightBlue

    if (compact) {
        Column(modifier) {
            Text(
                text = monthLabel,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor.copy(alpha = 0.85f),
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = today.toString(),
                    style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                    color = contentColor,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = SimpleDateFormat("EEEE", Locale.getDefault()).format(calendar.time),
                    style = MaterialTheme.typography.titleMedium,
                    color = contentColor.copy(alpha = 0.9f),
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            Text(
                text = if (daysInMonth - today == 0) "Last day of $monthLabel" else "${daysInMonth - today} days left in $monthLabel",
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.8f),
            )
        }
        return
    }

    Column(modifier) {
        Text(text = monthLabel, style = MaterialTheme.typography.titleMedium, color = contentColor)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            listOf("S", "M", "T", "W", "T", "F", "S").forEach { day ->
                Text(
                    text = day,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.6f),
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
            }
        }
        val cells = firstWeekday + daysInMonth
        val weeks = (cells + 6) / 7
        for (week in 0 until weeks) {
            Row(Modifier.fillMaxWidth()) {
                for (weekday in 0 until 7) {
                    val day = week * 7 + weekday - firstWeekday + 1
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(24.dp)
                            .padding(2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (day in 1..daysInMonth) {
                            val isToday = day == today
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(if (isToday) accent else Color.Transparent),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = day.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 11.sp,
                                    color = if (isToday) AndleTheme.colors.palette.navy else contentColor,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BatteryWidget(
    level: Int,
    charging: Boolean,
    modifier: Modifier = Modifier,
    contentColor: Color = AndleTheme.colors.onWallpaper,
) {
    val clamped = level.coerceIn(0, 100)
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(46.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = size.width * 0.11f
                drawArc(
                    color = contentColor.copy(alpha = 0.25f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                drawArc(
                    color = if (charging) Color(0xFF8FE3B0) else contentColor,
                    startAngle = -90f,
                    sweepAngle = 360f * clamped / 100f,
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
            Text(text = "$clamped", style = MaterialTheme.typography.titleSmall, color = contentColor)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text = if (charging) "Charging" else "Battery",
                style = MaterialTheme.typography.titleMedium,
                color = contentColor,
            )
            Text(
                text = "$clamped% remaining",
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.82f),
            )
        }
    }
}
