package com.andle.feature.home

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andle.core.common.dynamicbar.BarActivity
import com.andle.core.common.dynamicbar.BarActivityKind
import com.andle.core.common.dynamicbar.DynamicBarPlanner
import com.andle.core.designsystem.components.AndleIcons
import com.andle.core.designsystem.theme.AndleMotion
import com.andle.core.designsystem.theme.LocalMotionScale
import kotlinx.coroutines.delay

private data class CutoutRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val centerX: Int get() = (left + right) / 2
}

/**
 * The Dynamic Bar inside Andle's own screens (Home, Categories, Settings).
 *
 * It is drawn directly around the front camera cutout reported by Android's display cutout:
 * a black capsule that frames the camera with a theme-colored icon on one side and a count,
 * battery level or album art on the other. When the user grants "Display over other apps",
 * DynamicBarOverlayService draws the same bar above every app and this host steps aside.
 */
@Composable
fun DynamicBarHost(
    modifier: Modifier = Modifier,
    viewModel: DynamicBarViewModel = hiltViewModel(),
) {
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    if (!enabled) return
    val activities by viewModel.activities.collectAsStateWithLifecycle()
    val mediaArt by viewModel.mediaArtwork.collectAsStateWithLifecycle()
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val motionScale = LocalMotionScale.current
    val context = LocalContext.current

    var cutout by remember { mutableStateOf<CutoutRect?>(null) }
    LaunchedEffect(view, configuration) {
        fun read() {
            val rect = runCatching {
                view.rootWindowInsets?.displayCutout?.boundingRects
                    ?.firstOrNull { it.width() > 0 && it.height() > 0 }
            }.getOrNull()
            cutout = rect?.let { CutoutRect(it.left, it.top, it.right, it.bottom) }
        }
        read()
        if (cutout == null) view.post { read() }
    }

    var currentId by remember { mutableStateOf<String?>(null) }
    var expanded by remember { mutableStateOf(false) }

    val ordered = remember(activities) { DynamicBarPlanner.ordered(activities) }
    val current = DynamicBarPlanner.current(currentId, ordered)
    LaunchedEffect(ordered) {
        if (currentId == null || ordered.none { it.id == currentId }) currentId = ordered.firstOrNull()?.id
        if (ordered.size <= 1) expanded = false
    }
    LaunchedEffect(ordered.map { it.id }, expanded) {
        if (expanded || ordered.size <= 1) return@LaunchedEffect
        while (true) {
            delay(DynamicBarPlanner.CYCLE_MILLIS)
            currentId = DynamicBarPlanner.nextId(currentId, ordered)
        }
    }
    LaunchedEffect(expanded) {
        if (expanded) {
            delay(DynamicBarPlanner.EXPANDED_RESET_MILLIS)
            expanded = false
        }
    }

    val activity = current ?: return

    val cutoutWidthDp = with(density) { (cutout?.width ?: 24).toDp() }
    val cutoutHeightDp = with(density) { (cutout?.height ?: 24).toDp() }
    val barWidth = maxOf(84.dp, cutoutWidthDp + 72.dp)
    val barHeight = maxOf(26.dp, cutoutHeightDp + 8.dp)
    val barWidthPx = with(density) { barWidth.toPx() }.toInt()
    val barHeightPx = with(density) { barHeight.toPx() }.toInt()
    val centerXPx = cutout?.centerX ?: with(density) { configuration.screenWidthDp.dp.toPx() / 2f }.toInt()
    val leftPx = (centerXPx - barWidthPx / 2).coerceAtLeast(0)
    val topPx = cutout?.top ?: 0
    val accent = MaterialTheme.colorScheme.primary
    // Android's status bar window sits above every app window in the status-bar band, so taps
    // there never reach this composable. The tappable band therefore starts where the status
    // bar ends, directly beneath the visible capsule, and opens the same expanded card.
    val statusBarBottomPx = WindowInsets.statusBars.getBottom(density)

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .offset { IntOffset(leftPx, maxOf(statusBarBottomPx, topPx)) }
                .width(barWidth)
                .height(30.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "Expand Dynamic Bar",
                ) { expanded = !expanded },
        )
        Box(
            modifier = Modifier
                .offset { IntOffset(leftPx, topPx) }
                .width(barWidth)
                .height(barHeight)
                .clip(RoundedCornerShape(50))
                .background(Color.Black)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "Expand Dynamic Bar",
                ) { expanded = !expanded },
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val appIcon = if (activity.kind == BarActivityKind.NOTIFICATIONS) {
                    activity.packageName?.let { pkg -> remember(pkg) { viewModel.iconForPackage(pkg) } }
                } else {
                    null
                }
                DynamicBarLeftIcon(activity = activity, appIcon = appIcon, tint = accent)
                DynamicBarRightContent(activity = activity, mediaArt = mediaArt, tint = accent)
            }
            if (ordered.size > 1) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 3.dp, end = 5.dp)
                        .size(14.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClickLabel = "Next activity",
                        ) { currentId = DynamicBarPlanner.nextId(currentId, ordered) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(5.dp).clip(CircleShape).background(accent))
                }
            }
        }

        // The expanded card is centered under the capsule with its own width, so it stays
        // readable instead of being squeezed into the width of the bar.
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(AndleMotion.millis(200, motionScale))) +
                scaleIn(tween(AndleMotion.millis(220, motionScale)), initialScale = 0.94f),
            exit = fadeOut(tween(AndleMotion.millis(140, motionScale))) +
                scaleOut(tween(AndleMotion.millis(160, motionScale)), targetScale = 0.96f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset { IntOffset(0, topPx + barHeightPx + with(density) { 8.dp.roundToPx() }) },
        ) {
            DynamicBarCard(
                activity = activity,
                accent = accent,
                onAction = { action ->
                    when (action) {
                        BarActionKind.PLAY_PAUSE -> viewModel.togglePlay()
                        BarActionKind.NEXT -> viewModel.nextTrack()
                        BarActionKind.PREVIOUS -> viewModel.previousTrack()
                        BarActionKind.OPEN -> {
                            if (viewModel.open(activity)) expanded = false
                        }
                        BarActionKind.OPEN_APP -> {
                            if (viewModel.openApp(activity)) expanded = false
                        }
                        BarActionKind.HOTSPOT_SETTINGS -> {
                            val tether = Intent("android.settings.TETHER_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            val fallback = Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            val target = runCatching { context.packageManager.resolveActivity(tether, 0) }.getOrNull()
                                ?.let { tether } ?: fallback
                            runCatching { context.startActivity(target) }
                            expanded = false
                        }
                    }
                },
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .widthIn(max = 336.dp)
                    .fillMaxWidth(),
            )
        }
    }
}

private enum class BarActionKind { OPEN, PLAY_PAUSE, NEXT, PREVIOUS, HOTSPOT_SETTINGS, OPEN_APP }

@Composable
private fun DynamicBarLeftIcon(activity: BarActivity, appIcon: androidx.compose.ui.graphics.ImageBitmap?, tint: Color) {
    when (activity.kind) {
        BarActivityKind.NOTIFICATIONS -> {
            if (appIcon != null) {
                Image(
                    bitmap = appIcon,
                    contentDescription = activity.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(17.dp).clip(RoundedCornerShape(5.dp)),
                )
            } else {
                DynamicBarGlyph(AndleIcons.Bell, tint)
            }
        }
        BarActivityKind.MUSIC -> DynamicBarGlyph(AndleIcons.Music, tint)
        BarActivityKind.HOTSPOT -> DynamicBarGlyph(AndleIcons.Hotspot, tint)
        BarActivityKind.CHARGING -> DynamicBarGlyph(AndleIcons.Bolt, tint)
        BarActivityKind.CALL -> DynamicBarGlyph(AndleIcons.Phone, tint)
        BarActivityKind.NAVIGATION -> DynamicBarGlyph(AndleIcons.Navigation, tint)
    }
}

@Composable
private fun DynamicBarGlyph(icon: ImageVector, tint: Color) {
    Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(17.dp))
}

@Composable
private fun DynamicBarRightContent(activity: BarActivity, mediaArt: android.graphics.Bitmap?, tint: Color) {
    if (activity.kind == BarActivityKind.MUSIC && mediaArt != null) {
        Image(
            bitmap = mediaArt.asImageBitmap(),
            contentDescription = "Album cover",
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)),
        )
        return
    }
    val label = DynamicBarPlanner.rightLabel(activity)
    if (label.isNotBlank()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
    }
}

@Composable
private fun DynamicBarCard(
    activity: BarActivity,
    accent: Color,
    onAction: (BarActionKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardColor = Color(0xF20D0E12)
    val buttons = buildList {
        when (activity.kind) {
            BarActivityKind.MUSIC -> {
                add(BarActionKind.PREVIOUS to "Prev")
                add(BarActionKind.PLAY_PAUSE to if (activity.isPlaying) "Pause" else "Play")
                add(BarActionKind.NEXT to "Next")
                if (!activity.packageName.isNullOrBlank() && activity.title != "Media playing") add(BarActionKind.OPEN_APP to "Open app")
            }
            BarActivityKind.NOTIFICATIONS -> {
                add(BarActionKind.OPEN to "Open notification")
                if (!activity.packageName.isNullOrBlank()) add(BarActionKind.OPEN_APP to "Open app")
            }
            BarActivityKind.HOTSPOT -> add(BarActionKind.HOTSPOT_SETTINGS to "Hotspot settings")
            BarActivityKind.CALL, BarActivityKind.NAVIGATION -> add(BarActionKind.OPEN to "Open")
            BarActivityKind.CHARGING -> Unit
        }
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(cardColor)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(
            text = activity.title,
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (activity.subtitle.isNotBlank()) {
            Text(
                text = activity.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.82f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        activity.detail.take(3).forEach { line ->
            Text(
                text = line,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (buttons.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            buttons.chunked(3).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { (action, label) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.16f))
                                .clickable { onAction(action) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (action == BarActionKind.HOTSPOT_SETTINGS) accent else Color.White,
                                maxLines = 1,
                            )
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
