package com.andle.feature.notifications

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andle.core.common.notifications.NotificationGrouper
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The dedicated Notification Centre. It is completely separate from the Control Centre: it has
 * its own entry point (the notification button in the status bar), groups notifications by
 * application, expands long text, supports swipe-to-dismiss and clear-all, and mirrors every
 * dismissal to Android so a dismissed notification does not come back until its app posts again.
 */
@Composable
fun NotificationCentrePanel(
    prefs: AndlePreferences,
    onOpenControlCentre: () -> Unit,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NotificationsViewModel = hiltViewModel(),
) {
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    val groups = remember(notifications, prefs.notificationGrouping) {
        NotificationGrouper.group(notifications, prefs.notificationGrouping)
    }
    val clearableCount = notifications.count { it.isClearable }

    LaunchedEffect(Unit) { viewModel.refreshPermissions() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.background.copy(alpha = 0.98f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Notifications",
                    style = MaterialTheme.typography.headlineSmall,
                    color = scheme.onBackground,
                )
                Text(
                    text = "${formatClockTime(System.currentTimeMillis(), is24Hour)} · ${formatClockDate(System.currentTimeMillis())}",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            AndleCircleIconButton(
                icon = AndleIcons.Controls,
                contentDescription = "Open Control Centre",
                onClick = onOpenControlCentre,
                containerColor = scheme.surfaceContainerHigh,
                iconTint = scheme.onSurface,
            )
            Spacer(Modifier.width(8.dp))
            AndleCircleIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "Close Notification Centre",
                onClick = onClose,
                containerColor = scheme.surfaceContainerHigh,
                iconTint = scheme.onSurface,
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (message != null) {
                item(key = "message") { AndleInfoNote(text = message.orEmpty()) }
            }

            when {
                !permissions.hasNotificationAccess -> {
                    item(key = "permission") {
                        AndleCard(containerColor = scheme.surfaceContainerLow) {
                            Text(
                                text = "Notification access is off",
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Android only lets Andle list and dismiss notifications after you grant notification access. Andle never stores notification contents.",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(12.dp))
                            AndlePillButton(
                                text = "Allow notification access",
                                onClick = viewModel::openNotificationAccess,
                            )
                        }
                    }
                }
                notifications.isEmpty() -> {
                    item(key = "empty") {
                        AndleCard(containerColor = scheme.surfaceContainerLow) {
                            Text(
                                text = "You're all caught up",
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface,
                            )
                            Text(
                                text = "New notifications from your apps will appear here as they arrive.",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                else -> {
                    if (clearableCount > 0) {
                        item(key = "clear-all") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (groups.size == 1) "1 app" else "${groups.size} apps · $clearableCount clearable",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = scheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "Clear all",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = scheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable(role = Role.Button, onClick = viewModel::clearAll)
                                        .semantics { contentDescription = "Clear all clearable notifications" }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                    groups.forEachIndexed { index, group ->
                        item(key = "group-${group.first().packageName}-$index") {
                            NotificationGroupCard(
                                group = group,
                                onDismiss = viewModel::dismiss,
                                onAction = viewModel::sendAction,
                                onOpen = viewModel::activate,
                            )
                        }
                    }
                }
            }

            if (prefs.notificationHistory && permissions.hasNotificationAccess && history.isNotEmpty()) {
                item(key = "history") {
                    AndleCard(containerColor = scheme.surfaceContainerLow) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Dismissed earlier",
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "Clear",
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable(role = Role.Button, onClick = viewModel::clearHistory)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                        history.take(6).forEach { item ->
                            Text(
                                text = "${item.appLabel} · ${item.title}",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                        }
                        Text(
                            text = "History stays in memory for this session only.",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.outline,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }

            item(key = "actions") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionTile(
                        icon = AndleIcons.Controls,
                        label = "Control Centre",
                        modifier = Modifier.weight(1f),
                        onClick = onOpenControlCentre,
                    )
                    ActionTile(
                        icon = Icons.Rounded.Settings,
                        label = "Andle settings",
                        modifier = Modifier.weight(1f),
                        onClick = onOpenSettings,
                    )
                }
            }

            item(key = "note") {
                AndleInfoNote(
                    text = "Swipe a notification left or tap its dismiss button to remove it from Andle and from Android's own list. Ongoing notifications stay. Andle never stores notification contents.",
                )
            }
            item(key = "spacer") { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun NotificationGroupCard(
    group: List<AndleNotification>,
    onDismiss: (String) -> Unit,
    onAction: (NotificationAction) -> Unit,
    onOpen: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val first = group.first()
    var expanded by remember(first.packageName) { mutableStateOf(false) }
    AndleCard(
        containerColor = scheme.surfaceContainerLow,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppBadge(label = first.appLabel)
            Spacer(Modifier.width(10.dp))
            Text(
                text = first.appLabel,
                style = MaterialTheme.typography.titleSmall,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (group.size > 1) {
                Text(
                    text = if (expanded) "Show less" else "${group.size} notifications",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(role = Role.Button, onClick = { expanded = !expanded })
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        val visible = if (expanded || group.size == 1) group else group.take(1)
        visible.forEach { item ->
            SwipeableNotificationRow(
                item = item,
                onDismiss = onDismiss,
                onAction = onAction,
                onOpen = onOpen,
            )
        }
        if (!expanded && group.size > 1) {
            Text(
                text = "Show ${group.size - 1} more from ${first.appLabel}",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(role = Role.Button, onClick = { expanded = true })
                    .padding(horizontal = 4.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun SwipeableNotificationRow(
    item: AndleNotification,
    onDismiss: (String) -> Unit,
    onAction: (NotificationAction) -> Unit,
    onOpen: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart && item.isClearable) {
                onDismiss(item.key)
            }
            // The row disappears when the repository drops it; never leave a dismissed state behind.
            false
        },
    )
    SwipeToDismissBox(
        state = dismissState,
        modifier = Modifier.fillMaxWidth(),
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = item.isClearable,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(scheme.errorContainer)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = scheme.onErrorContainer,
                )
            }
        },
    ) {
        NotificationRow(item = item, onDismiss = onDismiss, onAction = onAction, onOpen = onOpen)
    }
}

@Composable
private fun NotificationRow(
    item: AndleNotification,
    onDismiss: (String) -> Unit,
    onAction: (NotificationAction) -> Unit,
    onOpen: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var textExpanded by remember(item.key) { mutableStateOf(false) }
    val canOpen = item.contentIntent != null
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .then(
                if (canOpen) {
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClickLabel = "Open notification", onClick = { onOpen(item.key) })
                } else {
                    Modifier
                },
            ),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val body = if (textExpanded && !item.bigText.isNullOrBlank()) item.bigText.orEmpty() else item.text
                if (body.isNotBlank()) {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = if (textExpanded) 12 else 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !item.bigText.isNullOrBlank()) { textExpanded = !textExpanded }
                            .semantics {
                                if (!item.bigText.isNullOrBlank()) {
                                    contentDescription = if (textExpanded) "Collapse notification text" else "Expand notification text"
                                }
                            },
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(item.timestamp)),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.outline,
                )
                if (item.isClearable) {
                    IconButton(onClick = { onDismiss(item.key) }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss ${item.title}",
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else {
                    Text(
                        text = if (item.isOngoing) "Ongoing" else "Pinned",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.outline,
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
                        color = scheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(scheme.secondaryContainer)
                            .clickable(role = Role.Button, onClick = { onAction(action) })
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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

@Composable
private fun AppBadge(label: String) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(AndleTheme.colors.palette.primary.copy(alpha = 0.16f))
            .border(1.dp, AndleTheme.colors.palette.primary.copy(alpha = 0.24f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label.trim().take(1).uppercase().ifEmpty { "?" },
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = scheme.primary,
        )
    }
}
