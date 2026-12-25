package com.andle.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andle.core.common.dynamicport.DynamicPortPlanner
import com.andle.core.common.dynamicport.PortEvent
import com.andle.core.common.dynamicport.PortEventType
import com.andle.core.designsystem.components.AndleIcons
import com.andle.core.designsystem.theme.AndleTheme
import com.andle.core.designsystem.theme.AndleMotion
import com.andle.core.designsystem.theme.LocalMotionScale

/**
 * Andle's Dynamic Port: a compact pill at the top of the screen that expands into a small island
 * listing every live activity. It only ever shows real events collected by DynamicPortRepository.
 */
@Composable
fun DynamicPortHost(
    modifier: Modifier = Modifier,
    viewModel: DynamicPortViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val motion = LocalMotionScale.current
    val colors = AndleTheme.colors
    val cornerRadius by animateDpAsState(
        targetValue = if (state.expanded) 30.dp else 24.dp,
        animationSpec = tween(AndleMotion.millis(280, motion)),
        label = "portCorner",
    )

    AnimatedVisibility(
        visible = state.visible,
        enter = fadeIn(tween(AndleMotion.millis(180, motion))) +
            scaleIn(tween(AndleMotion.millis(220, motion)), initialScale = 0.86f),
        exit = fadeOut(tween(AndleMotion.millis(140, motion))) +
            scaleOut(tween(AndleMotion.millis(160, motion)), targetScale = 0.9f),
        modifier = modifier,
    ) {
        val primary = state.primary ?: return@AnimatedVisibility
        val shape = RoundedCornerShape(cornerRadius)
        val portBackground = if (colors.isDark) Color(0xFF05090F) else Color(0xFF0A1524)

        Column(
            modifier = Modifier
                .widthIn(max = 348.dp)
                .clip(shape)
                .background(portBackground.copy(alpha = 0.97f))
                .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
                .animateContentSize(tween(AndleMotion.millis(260, motion))),
        ) {
            if (state.expanded) {
                ExpandedPort(
                    state = state,
                    viewModel = viewModel,
                    motion = motion,
                )
            } else {
                CompactPort(
                    state = state,
                    primary = primary,
                    onClick = viewModel::toggleExpanded,
                )
            }
        }
    }
}

@Composable
private fun CompactPort(
    state: DynamicPortUiState,
    primary: PortEvent,
    onClick: () -> Unit,
) {
    val extra = state.secondaryCount + (primary.count - 1).coerceAtLeast(0)
    Row(
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clickable(role = Role.Button, onClickLabel = "Expand Dynamic Port", onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = buildString {
                    append("Dynamic Port. ${primary.title}")
                    if (primary.subtitle.isNotBlank()) append(", ${primary.subtitle}")
                    if (extra > 0) append(", $extra more active")
                    append(". Tap to expand")
                }
            }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PortGlyph(type = primary.type, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            text = DynamicPortPlanner.compactLabel(primary),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        primary.progress?.let { progress ->
            Spacer(Modifier.width(8.dp))
            ProgressTrack(progress = progress, tint = portTint(primary.type))
        }
        if (extra > 0) {
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.16f))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "+$extra",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White.copy(alpha = 0.9f),
                )
            }
        }
    }
}

@Composable
private fun ExpandedPort(
    state: DynamicPortUiState,
    viewModel: DynamicPortViewModel,
    motion: Float,
) {
    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(portTint(state.primary?.type ?: PortEventType.MEDIA)),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Dynamic Port",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White.copy(alpha = 0.86f),
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = viewModel::collapse,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Collapse Dynamic Port",
                    tint = Color.White.copy(alpha = 0.82f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        state.events.forEach { event ->
            PortEventRow(
                event = event,
                onToggleMedia = viewModel::toggleMedia,
                onSkipMedia = viewModel::skipNext,
                onToggleTimer = viewModel::toggleTimer,
                onCancelTimer = viewModel::cancelTimer,
                onToggleStopwatch = viewModel::toggleStopwatch,
                onResetStopwatch = viewModel::resetStopwatch,
                onOpen = { viewModel.openEvent(event) },
            )
        }
        val hasTimer = state.events.any { it.type == PortEventType.TIMER }
        val hasStopwatch = state.events.any { it.type == PortEventType.STOPWATCH }
        if (!hasTimer || !hasStopwatch) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!hasTimer) {
                    PortActionChip(label = "Timer 5:00") { viewModel.startTimer(5) }
                    PortActionChip(label = "10:00") { viewModel.startTimer(10) }
                }
                if (!hasStopwatch) {
                    PortActionChip(label = "Stopwatch") { viewModel.toggleStopwatch() }
                }
            }
        }
    }
}

@Composable
private fun PortEventRow(
    event: PortEvent,
    onToggleMedia: () -> Unit,
    onSkipMedia: () -> Unit,
    onToggleTimer: () -> Unit,
    onCancelTimer: () -> Unit,
    onToggleStopwatch: () -> Unit,
    onResetStopwatch: () -> Unit,
    onOpen: () -> Unit,
) {
    val clickable = event.type != PortEventType.TIMER && event.type != PortEventType.STOPWATCH
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(
                if (clickable) {
                    Modifier.clickable(role = Role.Button, onClickLabel = "Open", onClick = onOpen)
                } else {
                    Modifier
                },
            )
            .padding(vertical = 6.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(portTint(event.type).copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            PortGlyph(type = event.type, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (event.type == PortEventType.NOTIFICATION && event.count > 1) {
                    "${event.title} · ${event.count}"
                } else {
                    event.title
                },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (event.subtitle.isNotBlank()) {
                Text(
                    text = event.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        when (event.type) {
            PortEventType.MEDIA -> {
                PortIconButton(
                    icon = if (event.isPlaying) AndleIcons.Pause else Icons.Rounded.PlayArrow,
                    description = if (event.isPlaying) "Pause media" else "Play media",
                    onClick = onToggleMedia,
                )
                PortIconButton(
                    icon = Icons.Rounded.KeyboardArrowRight,
                    description = "Next track",
                    onClick = onSkipMedia,
                )
            }
            PortEventType.TIMER -> {
                if (event.id == "timer-done") {
                    PortIconButton(icon = Icons.Rounded.Close, description = "Dismiss timer", onClick = onCancelTimer)
                } else {
                    PortIconButton(
                        icon = if (event.title == "Timer paused") Icons.Rounded.PlayArrow else AndleIcons.Pause,
                        description = if (event.title == "Timer paused") "Resume timer" else "Pause timer",
                        onClick = onToggleTimer,
                    )
                    PortIconButton(icon = Icons.Rounded.Close, description = "Cancel timer", onClick = onCancelTimer)
                }
            }
            PortEventType.STOPWATCH -> {
                PortIconButton(
                    icon = if (event.title == "Stopwatch paused") Icons.Rounded.PlayArrow else AndleIcons.Pause,
                    description = if (event.title == "Stopwatch paused") "Resume stopwatch" else "Pause stopwatch",
                    onClick = onToggleStopwatch,
                )
                PortIconButton(icon = AndleIcons.Refresh, description = "Reset stopwatch", onClick = onResetStopwatch)
            }
            else -> {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.5f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun PortIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(34.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = Color.White.copy(alpha = 0.92f),
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun PortActionChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.1f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.9f),
        )
    }
}

@Composable
private fun PortGlyph(type: PortEventType, modifier: Modifier = Modifier) {
    Icon(
        imageVector = glyphFor(type),
        contentDescription = null,
        tint = portTint(type),
        modifier = modifier,
    )
}

@Composable
private fun ProgressTrack(progress: Float, tint: Color) {
    Box(
        modifier = Modifier
            .width(34.dp)
            .height(4.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.2f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(4.dp)
                .clip(RoundedCornerShape(50))
                .background(tint),
        )
    }
}

private fun glyphFor(type: PortEventType): ImageVector = when (type) {
    PortEventType.CALL -> AndleIcons.Phone
    PortEventType.NAVIGATION -> AndleIcons.Navigation
    PortEventType.TIMER -> AndleIcons.Timer
    PortEventType.STOPWATCH -> AndleIcons.Stopwatch
    PortEventType.MEDIA -> AndleIcons.Volume
    PortEventType.SCREEN_RECORDING -> AndleIcons.Record
    PortEventType.HOTSPOT -> AndleIcons.Hotspot
    PortEventType.UNLOCK -> AndleIcons.Unlock
    PortEventType.NOTIFICATION -> AndleIcons.Bell
    PortEventType.CHARGING -> AndleIcons.Bolt
}

private fun portTint(type: PortEventType): Color = when (type) {
    PortEventType.CALL -> Color(0xFF7EE2A8)
    PortEventType.NAVIGATION -> Color(0xFF8CB8FF)
    PortEventType.TIMER -> Color(0xFFFFC46B)
    PortEventType.STOPWATCH -> Color(0xFF9BE8FF)
    PortEventType.MEDIA -> Color(0xFFFF9DBD)
    PortEventType.SCREEN_RECORDING -> Color(0xFFFF7A7A)
    PortEventType.HOTSPOT -> Color(0xFF8CE0C8)
    PortEventType.UNLOCK -> Color(0xFFCFE0FF)
    PortEventType.NOTIFICATION -> Color(0xFFA9C7F3)
    PortEventType.CHARGING -> Color(0xFF9BE8B8)
}
