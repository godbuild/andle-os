package com.andle.feature.widgets

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.andle.core.designsystem.components.GlassCard
import com.andle.core.designsystem.theme.AndleMotion
import com.andle.core.designsystem.theme.AndleTheme
import com.andle.core.designsystem.theme.LocalMotionScale
import com.andle.platform.model.SystemStatus
import com.andle.platform.model.WeatherSnapshot
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

data class SmartStackConfig(
    val rotationSeconds: Int = 1800,
    val showClock: Boolean = true,
    val showWeather: Boolean = true,
    val showCalendar: Boolean = true,
    val showBattery: Boolean = true,
    val solid: Boolean = false,
    val order: String = "clock,weather,calendar,battery",
    /** App widget ids the user added to the Smart Stack from the widget picker. */
    val widgetIds: List<Int> = emptyList(),
) {
    val cardCount: Int
        get() = orderedCards().size

    /**
     * Cards in user order. Built-in cards are "clock", "weather", "calendar" and "battery";
     * user-added widgets are "widget:<appWidgetId>". Unknown keys are ignored and any enabled
     * card that is missing from the order is appended.
     */
    fun orderedCards(): List<SmartCard> {
        val tokens = order.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val ordered = buildList {
            tokens.forEach { token ->
                when (token) {
                    "clock" -> if (showClock) add(SmartCard.CLOCK)
                    "weather" -> if (showWeather) add(SmartCard.WEATHER)
                    "calendar" -> if (showCalendar) add(SmartCard.CALENDAR)
                    "battery" -> if (showBattery) add(SmartCard.BATTERY)
                    else -> {
                        val id = token.removePrefix("widget:").toIntOrNull()
                        if (token.startsWith("widget:") && id != null && id in widgetIds) {
                            add(SmartCard.AppWidget(id))
                        }
                    }
                }
            }
            builtInCards().forEach { card ->
                if (card.enabled() && card !in this) add(card)
            }
            widgetIds.forEach { id ->
                val card = SmartCard.AppWidget(id)
                if (card !in this) add(card)
            }
        }
        return ordered.distinct()
    }

    private fun builtInCards(): List<SmartCard> =
        listOf(SmartCard.CLOCK, SmartCard.WEATHER, SmartCard.CALENDAR, SmartCard.BATTERY)

    private fun SmartCard.enabled(): Boolean = when (this) {
        SmartCard.CLOCK -> showClock
        SmartCard.WEATHER -> showWeather
        SmartCard.CALENDAR -> showCalendar
        SmartCard.BATTERY -> showBattery
        is SmartCard.AppWidget -> true
    }
}

sealed interface SmartCard {
    data object CLOCK : SmartCard
    data object WEATHER : SmartCard
    data object CALENDAR : SmartCard
    data object BATTERY : SmartCard
    data class AppWidget(val appWidgetId: Int) : SmartCard
}

/**
 * Smart Stack: a glass deck of Andle widgets. Swipe vertically or tap to cycle through the
 * built-in cards; added app widgets keep their own taps and gestures and are cycled with the
 * arrow (or automatic rotation). It can rotate automatically on a configurable interval.
 */
@Composable
fun SmartStackWidget(
    status: SystemStatus,
    weather: WeatherSnapshot?,
    config: SmartStackConfig,
    modifier: Modifier = Modifier,
    onOpenWeatherSettings: (() -> Unit)? = null,
    widgetHostManager: com.andle.platform.widgets.WidgetHostManager? = null,
) {
    val cards = config.orderedCards()
    if (cards.isEmpty()) return
    val colors = AndleTheme.colors
    val motionScale = LocalMotionScale.current
    var index by remember { mutableIntStateOf(0) }
    val safeIndex = index.coerceIn(0, cards.lastIndex)
    val hostedCard = cards.getOrNull(safeIndex) is SmartCard.AppWidget
    var dragAccum by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(config.rotationSeconds, cards.size) {
        if (config.rotationSeconds > 0 && cards.size > 1) {
            while (true) {
                delay(config.rotationSeconds * 1000L)
                index = (index + 1) % cards.size
            }
        }
    }

    // Built-in cards cycle on tap and vertical swipe. A hosted app widget needs its own touches
    // (buttons, lists, toggles), so its card is cycled with the arrow button instead.
    val cycleModifier = if (hostedCard) {
        Modifier
    } else {
        Modifier
            .pointerInput(cards.size) {
                detectVerticalDragGestures(
                    onDragStart = { dragAccum = 0f },
                    onVerticalDrag = { change, amount ->
                        change.consume()
                        dragAccum += amount
                    },
                    onDragEnd = {
                        val from = index.coerceIn(0, cards.lastIndex)
                        if (dragAccum < -24f) {
                            index = (from + 1) % cards.size
                        } else if (dragAccum > 24f) {
                            index = (from - 1 + cards.size) % cards.size
                        }
                        dragAccum = 0f
                    },
                    onDragCancel = { dragAccum = 0f },
                )
            }
            .clickable { index = (index.coerceIn(0, cards.lastIndex) + 1) % cards.size }
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .height(108.dp)
            .then(cycleModifier),
        strong = config.solid,
        contentPadding = PaddingValues(
            horizontal = if (hostedCard) 10.dp else 18.dp,
            vertical = if (hostedCard) 8.dp else 12.dp,
        ),
    ) {
        AnimatedContent(
            targetState = safeIndex,
            transitionSpec = {
                if (AndleMotion.isReduced(motionScale)) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else {
                    (slideInVertically(tween(AndleMotion.millis(220, motionScale))) { it / 2 } +
                        fadeIn(tween(AndleMotion.millis(180, motionScale)))) togetherWith
                        (slideOutVertically(tween(AndleMotion.millis(180, motionScale))) { -it / 2 } +
                            fadeOut(tween(AndleMotion.millis(140, motionScale))))
                }
            },
            label = "smartStackCard",
        ) { current ->
            Box(modifier = Modifier.fillMaxSize()) {
                val card = cards.getOrNull(current) ?: return@AnimatedContent
                when (card) {
                    SmartCard.CLOCK -> Row(verticalAlignment = Alignment.CenterVertically) {
                        ClockDateWidget(
                            status = status,
                            style = com.andle.core.common.model.ClockStyle.INLINE,
                            contentColor = colors.onWallpaper,
                            shadowed = false,
                        )
                    }
                    SmartCard.WEATHER -> {
                        if (weather != null && weather.isValid) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                WeatherGlyph(weather.kind, colors.onWallpaper, Modifier.size(40.dp))
                                Column {
                                    Text(
                                        text = "${weather.temperatureC.roundToInt()}°  ${weather.description}",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = colors.onWallpaper,
                                    )
                                    Text(
                                        text = buildString {
                                            append(weather.city)
                                            if (!weather.highC.isNaN() && !weather.lowC.isNaN()) {
                                                append("  H ${weather.highC.roundToInt()}° · L ${weather.lowC.roundToInt()}°")
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onWallpaper.copy(alpha = 0.84f),
                                    )
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable(enabled = onOpenWeatherSettings != null) { onOpenWeatherSettings?.invoke() },
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text("Weather", style = MaterialTheme.typography.titleLarge, color = colors.onWallpaper)
                                Text(
                                    text = "Tap to choose a city for the forecast",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onWallpaper.copy(alpha = 0.84f),
                                )
                            }
                        }
                    }
                    SmartCard.CALENDAR -> CalendarWidget(
                        todayMillis = status.timeMillis,
                        contentColor = colors.onWallpaper,
                        compact = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                    SmartCard.BATTERY -> BatteryWidget(
                        level = status.batteryLevel,
                        charging = status.isCharging,
                        contentColor = colors.onWallpaper,
                        modifier = Modifier.fillMaxSize(),
                    )
                    is SmartCard.AppWidget -> {
                        val host = widgetHostManager
                        if (host != null) {
                            androidx.compose.runtime.key(card.appWidgetId) {
                                HostedWidget(
                                    appWidgetId = card.appWidgetId,
                                    widgetHostManager = host,
                                    modifier = Modifier.fillMaxSize().padding(end = 12.dp),
                                )
                            }
                        } else {
                            Text(
                                text = "Widget unavailable",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onWallpaper,
                            )
                        }
                    }
                }
            }
        }

        if (cards.size > 1) {
            Column(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                cards.indices.forEach { i ->
                    Box(
                        modifier = Modifier
                            .size(if (i == safeIndex) 7.dp else 5.dp)
                            .clip(CircleShape)
                            .background(if (i == safeIndex) colors.onWallpaper else colors.onWallpaper.copy(alpha = 0.38f)),
                    )
                }
            }
        }

        if (hostedCard && cards.size > 1) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(onClickLabel = "Next card") {
                        index = (index.coerceIn(0, cards.lastIndex) + 1) % cards.size
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Next Smart Stack card",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
