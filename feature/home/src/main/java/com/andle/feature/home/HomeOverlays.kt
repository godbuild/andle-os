package com.andle.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.andle.core.common.model.HomePageItems
import com.andle.core.common.model.InstalledApp
import com.andle.core.designsystem.components.AndleCard
import com.andle.core.designsystem.components.AndleIcons
import com.andle.core.designsystem.components.AndleInfoNote
import com.andle.core.designsystem.components.AndlePillButton
import com.andle.core.designsystem.theme.AndleTheme
import com.andle.feature.applibrary.AppIcon
import com.andle.platform.apps.AppRepository

data class AppOption(
    val label: String,
    val icon: ImageVector,
    val destructive: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
fun FolderOverlay(
    state: HomeUiState,
    apps: List<InstalledApp>,
    appRepository: AppRepository,
    actions: HomeActions,
    onClose: () -> Unit,
    onRemoveApp: (String) -> Unit,
    onAddApps: () -> Unit,
    onRename: () -> Unit,
    onDeleteFolder: () -> Unit,
) {
    val folder = state.openFolder ?: return
    val colors = AndleTheme.colors
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(32.dp)

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.42f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClose,
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .clip(shape)
                .background(colors.glassStrong)
                .border(1.dp, colors.glassBorder, shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onGlass,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (state.editMode) {
                    IconButton(onClick = onRename) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Rename ${folder.name}", tint = colors.onGlass)
                    }
                    IconButton(onClick = onDeleteFolder) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete ${folder.name}", tint = colors.onGlass)
                    }
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close folder", tint = colors.onGlass)
                }
            }
            if (state.editMode) {
                Spacer(Modifier.height(4.dp))
                AndlePillButton(text = "Add apps to folder", onClick = onAddApps, filled = false)
            }
            Spacer(Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (apps.isEmpty()) {
                    Text(
                        text = "This folder is empty. Long-press Home, then use \"Add apps to folder\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onGlassMuted,
                    )
                }
                apps.chunked(4).forEach { rowApps ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        rowApps.forEach { app ->
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                AppIcon(
                                    app = app,
                                    appRepository = appRepository,
                                    size = 54.dp,
                                    showLabel = state.prefs.showIconLabels,
                                    labelColor = colors.onGlass,
                                    iconPackKey = state.prefs.iconPackPackage,
                                    dimmed = state.editMode,
                                    onClick = {
                                        if (!state.editMode) actions.onOpenApp(app.appKey)
                                    },
                                    onLongClick = {
                                        if (!state.editMode) actions.onOpenAppOptions(app)
                                    },
                                )
                                if (state.editMode) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(2.dp)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(scheme.surface)
                                            .clickable { onRemoveApp(app.appKey) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove ${app.label} from folder",
                                            tint = scheme.onSurface,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                }
                            }
                        }
                        repeat(4 - rowApps.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppOptionsSheet(
    app: InstalledApp,
    appRepository: AppRepository,
    iconPackKey: String,
    options: List<AppOption>,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = scheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(
                    app = app,
                    appRepository = appRepository,
                    size = 48.dp,
                    showLabel = false,
                    iconPackKey = iconPackKey,
                )
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.titleLarge,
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
            }
            Spacer(Modifier.height(8.dp))
            options.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            option.onClick()
                            onDismiss()
                        }
                        .padding(horizontal = 4.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = option.icon,
                        contentDescription = null,
                        tint = if (option.destructive) scheme.error else scheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (option.destructive) scheme.error else scheme.onSurface,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAppsSheet(
    title: String,
    apps: List<InstalledApp>,
    appRepository: AppRepository,
    iconPackKey: String,
    onPick: (InstalledApp) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            apps
        } else {
            apps.filter { it.label.contains(trimmed, ignoreCase = true) || it.packageName.contains(trimmed, ignoreCase = true) }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = scheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface)
            Spacer(Modifier.height(10.dp))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                cursorBrush = SolidColor(scheme.primary),
                modifier = Modifier.fillMaxWidth(),
            ) { inner ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(23.dp))
                        .background(AndleTheme.colors.searchFill)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Search apps",
                                style = MaterialTheme.typography.bodyLarge,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        inner()
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (filtered.isEmpty()) {
                Text(
                    text = "No matching apps.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
            LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                items(filtered, key = { it.appKey }) { app ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onPick(app) }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(
                            app = app,
                            appRepository = appRepository,
                            size = 40.dp,
                            showLabel = false,
                            iconPackKey = iconPackKey,
                        )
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
                                text = app.category.displayName,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add ${app.label}",
                            tint = scheme.primary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            AndlePillButton(text = "Done", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageManagerSheet(
    pages: List<HomePageItems>,
    currentPage: Int,
    onSelect: (Int) -> Unit,
    onAdd: () -> Unit,
    onRemove: (Long) -> Unit,
    onMove: (Long, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = scheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(text = "Home pages", style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Reorder pages, remove empty pages, or add a new one. Empty pages can be removed; at least one page always stays.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                items(pages, key = { it.page.id }) { page ->
                    val index = pages.indexOf(page)
                    val itemCount = page.items.size
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onSelect(index)
                                    onDismiss()
                                }
                                .padding(vertical = 6.dp),
                        ) {
                            Text(
                                text = "Page ${index + 1}${if (index == currentPage) " · current" else ""}",
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface,
                            )
                            Text(
                                text = if (itemCount == 0) "Empty page" else "$itemCount items",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onMove(page.page.id, index - 1) }, enabled = index > 0) {
                            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move page up", tint = scheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onMove(page.page.id, index + 1) }, enabled = index < pages.lastIndex) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move page down", tint = scheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onRemove(page.page.id) }, enabled = itemCount == 0 && pages.size > 1) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Remove page",
                                tint = if (itemCount == 0 && pages.size > 1) scheme.error else scheme.outline,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            AndlePillButton(text = "Add page", onClick = onAdd, modifier = Modifier.fillMaxWidth(), icon = Icons.Rounded.Add)
            Spacer(Modifier.height(8.dp))
            AndleInfoNote(text = "To remove an empty page, use the delete button. Pages with apps stay until you remove their items in edit mode.")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SplitScreenSheet(
    apps: List<InstalledApp>,
    appRepository: AppRepository,
    iconPackKey: String,
    onStart: (InstalledApp, InstalledApp) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var first by remember { mutableStateOf<InstalledApp?>(null) }
    var second by remember { mutableStateOf<InstalledApp?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = scheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(text = "Split screen", style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface)
            Spacer(Modifier.height(4.dp))
            AndleInfoNote(
                text = "Pick two apps. Andle asks Android for side-by-side placement; support depends on your device and each app. If split screen isn't available, both apps open normally.",
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = when {
                    first == null -> "Choose the first app"
                    second == null -> "Choose the second app (${first?.label} is first)"
                    else -> "${first?.label}  |  ${second?.label}"
                },
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                items(apps, key = { it.appKey }) { app ->
                    val isFirst = first?.appKey == app.appKey
                    val isSecond = second?.appKey == app.appKey
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                when {
                                    isFirst -> {
                                        first = null
                                        second = null
                                    }
                                    first == null -> first = app
                                    isSecond -> second = null
                                    second == null -> second = app
                                    else -> second = app
                                }
                            }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(
                            app = app,
                            appRepository = appRepository,
                            size = 40.dp,
                            showLabel = false,
                            iconPackKey = iconPackKey,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = app.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (isFirst || isSecond) {
                            Text(
                                text = if (isFirst) "First" else "Second",
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.primary,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            val a = first
            val b = second
            AndlePillButton(
                text = "Open in split screen",
                onClick = {
                    if (a != null && b != null) {
                        onStart(a, b)
                        onDismiss()
                    }
                },
                enabled = a != null && b != null,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun RecentsOverlay(
    recents: List<InstalledApp>,
    appRepository: AppRepository,
    iconPackKey: String,
    hasUsageAccess: Boolean,
    onOpenApp: (String) -> Unit,
    onOpenUsageAccess: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = AndleTheme.colors
    val scheme = MaterialTheme.colorScheme
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClose,
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Recents",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onWallpaper,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close recents", tint = colors.onWallpaper)
                }
            }
            if (!hasUsageAccess || recents.isEmpty()) {
                AndleCard(containerColor = scheme.surfaceContainerLow) {
                    Text(
                        text = "No recent apps yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Andle's recents switcher lists apps you recently opened using Android's usage access. Android keeps its own system Recents; a third-party launcher cannot replace it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    if (!hasUsageAccess) {
                        Spacer(Modifier.height(10.dp))
                        AndlePillButton(text = "Allow usage access", onClick = onOpenUsageAccess)
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    recents.take(6).chunked(2).forEach { rowApps ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            rowApps.forEach { app ->
                                Surface(
                                    onClick = { onOpenApp(app.appKey) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(26.dp),
                                    color = colors.glassStrong,
                                    contentColor = colors.onWallpaper,
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        AppIcon(
                                            app = app,
                                            appRepository = appRepository,
                                            size = 52.dp,
                                            showLabel = false,
                                            iconPackKey = iconPackKey,
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = app.label,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.onWallpaper,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            if (rowApps.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RenameDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    com.andle.core.designsystem.components.AndleTextPromptDialog(
        title = title,
        initial = initial,
        confirmLabel = confirmLabel,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

@Composable
fun MessagePill(message: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
        )
    }
}
