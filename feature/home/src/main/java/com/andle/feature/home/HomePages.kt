package com.andle.feature.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.andle.core.common.layout.GridSpec
import com.andle.core.common.model.AppFolder
import com.andle.core.common.model.FolderStyle
import com.andle.core.common.model.HomeItem
import com.andle.core.common.model.HomeItemType
import com.andle.core.common.model.HomePageItems
import com.andle.core.common.model.InstalledApp
import com.andle.core.designsystem.components.AndleDivider
import com.andle.core.designsystem.components.AndleIcons
import com.andle.core.designsystem.components.GlassCard
import com.andle.core.designsystem.theme.AndleTheme
import com.andle.feature.categories.AppIcon
import com.andle.feature.widgets.HostedWidget
import com.andle.platform.apps.AppRepository
import com.andle.platform.widgets.WidgetHostManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

data class HomeActions(
    val onOpenApp: (String) -> Unit,
    val onOpenFolder: (Long) -> Unit,
    val onEnterEditMode: () -> Unit,
    val onExitEditMode: () -> Unit,
    val onToggleAppSelection: (String) -> Unit,
    val onCreateFolder: () -> Unit,
    val onOpenAddApp: () -> Unit,
    val onOpenWidgetPicker: () -> Unit,
    val onOpenPageManager: () -> Unit,
    val onAddPage: () -> Unit,
    val onRemoveItem: (Long) -> Unit,
    val onRemoveWidget: (Int) -> Unit,
    val onResizeWidget: (Long) -> Unit,
    val onResizeWidgetHeight: (Long) -> Unit,
    val onMoveWidget: (Long, Int) -> Unit,
    val onReorder: (Long, Int, Int) -> Unit,
    val onOpenAppOptions: (InstalledApp) -> Unit,
    val onOpenDockOptions: (InstalledApp) -> Unit,
)

@Composable
fun HomePager(
    state: HomeUiState,
    gridSpec: GridSpec,
    appsGridSpec: GridSpec = gridSpec,
    appRepository: AppRepository,
    widgetHostManager: WidgetHostManager,
    actions: HomeActions,
    selectedKeys: Set<String>,
    pagerState: PagerState,
    modifier: Modifier = Modifier,
    /** Main-home-screen content (clock, weather, Smart Stack, suggestions): Page 1 only. */
    header: (@Composable () -> Unit)? = null,
    /** Content of the Categories page that always follows the last app page. */
    categoriesContent: (@Composable () -> Unit)? = null,
) {
    HorizontalPager(
        state = pagerState,
        modifier = modifier.fillMaxSize(),
        userScrollEnabled = !state.editMode,
        pageSpacing = 20.dp,
        beyondViewportPageCount = 1,
    ) { pageIndex ->
        val page = state.layout.pages.getOrNull(pageIndex)
        if (page == null) {
            // Everything after the app pages is the Categories page.
            if (categoriesContent != null) categoriesContent()
            return@HorizontalPager
        }
        Column(modifier = Modifier.fillMaxSize()) {
            if (pageIndex == 0 && header != null) header()
            HomePageContent(
                page = page,
                state = state,
                gridSpec = if (pageIndex == 0) gridSpec else appsGridSpec,
                appRepository = appRepository,
                widgetHostManager = widgetHostManager,
                actions = actions,
                selectedKeys = selectedKeys,
            )
        }
    }
}

@Composable
private fun HomePageContent(
    page: HomePageItems,
    state: HomeUiState,
    gridSpec: GridSpec,
    appRepository: AppRepository,
    widgetHostManager: WidgetHostManager,
    actions: HomeActions,
    selectedKeys: Set<String>,
) {
    val columns = gridSpec.columns
    val widgets = page.items.filter { it.type == HomeItemType.WIDGET && it.widgetId != null }
    val tiles = page.items.filter { it.type == HomeItemType.APP || it.type == HomeItemType.FOLDER }
    val density = LocalDensity.current
    val cellWidthPx = with(density) { gridSpec.cellWidthDp.dp.toPx() }
    val cellHeightPx = with(density) { gridSpec.cellHeightDp.dp.toPx() }
    val cellHeight = gridSpec.cellHeightDp.dp

    var dragFrom by remember(page.page.id) { mutableIntStateOf(-1) }
    var dragTarget by remember(page.page.id) { mutableIntStateOf(-1) }
    var dragDelta by remember(page.page.id) { mutableStateOf(Offset.Zero) }

    Column(modifier = Modifier.fillMaxSize()) {
        if (widgets.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                widgets.forEachIndexed { widgetIndex, item ->
                    val widgetId = item.widgetId ?: return@forEachIndexed
                    val span = item.colSpan.coerceIn(1, columns)
                    val tail = if (item.rowSpan >= 2) 184.dp else 108.dp
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(span.toFloat() / columns)
                                .height(tail)
                                .align(Alignment.Center)
                                .clip(RoundedCornerShape(24.dp)),
                        ) {
                            HostedWidget(
                                appWidgetId = widgetId,
                                widgetHostManager = widgetHostManager,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        if (state.editMode) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(4.dp)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                WidgetChromeChip(
                                    label = if (span >= columns) "Narrow" else "Wide",
                                    onClick = { actions.onResizeWidget(item.id) },
                                )
                                WidgetChromeChip(
                                    label = if (item.rowSpan >= 2) "Short" else "Tall",
                                    onClick = { actions.onResizeWidgetHeight(item.id) },
                                )
                                WidgetChromeChip(
                                    label = "Up",
                                    enabled = widgetIndex > 0,
                                    onClick = { actions.onMoveWidget(item.id, -1) },
                                )
                                WidgetChromeChip(
                                    label = "Down",
                                    enabled = widgetIndex < widgets.lastIndex,
                                    onClick = { actions.onMoveWidget(item.id, 1) },
                                )
                                WidgetChromeChip(
                                    label = "Remove",
                                    onClick = { actions.onRemoveWidget(widgetId) },
                                )
                            }
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(state.editMode, tiles, gridSpec) {
                    if (!state.editMode) return@pointerInput
                    detectDragGesturesAfterLongPress(
                        onDragStart = { position ->
                            val index = tileIndexAt(position, tiles.size, columns, cellWidthPx, cellHeightPx)
                            if (index in tiles.indices && tiles[index].type == HomeItemType.APP) {
                                dragFrom = index
                                dragTarget = index
                                dragDelta = Offset.Zero
                            }
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            if (dragFrom >= 0) {
                                dragDelta += dragAmount
                                val origin = tileCenter(dragFrom, columns, cellWidthPx, cellHeightPx)
                                val pointer = origin + dragDelta
                                val col = (pointer.x / cellWidthPx).toInt().coerceIn(0, columns - 1)
                                val row = (pointer.y / cellHeightPx).toInt().coerceAtLeast(0)
                                val target = (row * columns + col).coerceIn(0, (tiles.size - 1).coerceAtLeast(0))
                                if (target in tiles.indices && tiles[target].type == HomeItemType.APP) {
                                    dragTarget = target
                                }
                            }
                        },
                        onDragEnd = {
                            if (dragFrom >= 0 && dragTarget >= 0 && dragFrom != dragTarget) {
                                actions.onReorder(page.page.id, dragFrom, dragTarget)
                            }
                            dragFrom = -1
                            dragTarget = -1
                            dragDelta = Offset.Zero
                        },
                        onDragCancel = {
                            dragFrom = -1
                            dragTarget = -1
                            dragDelta = Offset.Zero
                        },
                    )
                },
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                tiles.chunked(columns).forEachIndexed { rowIndex, rowTiles ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(cellHeight)
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(gridSpec.horizontalSpacingDp.dp),
                    ) {
                        rowTiles.forEachIndexed { colIndex, item ->
                            val index = rowIndex * columns + colIndex
                            val dragging = index == dragFrom
                            val highlighted = state.editMode && dragFrom >= 0 && dragTarget == index && dragFrom != dragTarget
                            val cellModifier = if (dragging) {
                                Modifier
                                    .weight(1f)
                                    .graphicsLayer {
                                        translationX = dragDelta.x
                                        translationY = dragDelta.y
                                        scaleX = 1.08f
                                        scaleY = 1.08f
                                    }
                            } else {
                                Modifier.weight(1f)
                            }
                            HomeTile(
                                item = item,
                                state = state,
                                appRepository = appRepository,
                                iconSizeDp = gridSpec.iconSizeDp,
                                selected = item.type == HomeItemType.APP && item.refId != null && item.refId in selectedKeys,
                                highlighted = highlighted,
                                modifier = cellModifier,
                                actions = actions,
                            )
                        }
                        repeat(columns - rowTiles.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

private fun tileIndexAt(
    position: Offset,
    count: Int,
    columns: Int,
    cellWidthPx: Float,
    cellHeightPx: Float,
): Int {
    if (count == 0 || cellWidthPx <= 0f || cellHeightPx <= 0f) return -1
    val col = (position.x / cellWidthPx).toInt().coerceIn(0, columns - 1)
    val row = (position.y / cellHeightPx).toInt().coerceAtLeast(0)
    return (row * columns + col).coerceIn(0, count - 1)
}

private fun tileCenter(index: Int, columns: Int, cellWidthPx: Float, cellHeightPx: Float): Offset {
    val row = index / columns
    val col = index % columns
    return Offset((col + 0.5f) * cellWidthPx, (row + 0.5f) * cellHeightPx)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeTile(
    item: HomeItem,
    state: HomeUiState,
    appRepository: AppRepository,
    iconSizeDp: Float,
    selected: Boolean,
    highlighted: Boolean,
    modifier: Modifier,
    actions: HomeActions,
) {
    val colors = AndleTheme.colors
    when (item.type) {
        HomeItemType.APP -> {
            val app = item.refId?.let { state.appsByKey[it] } ?: return
            Box(
                modifier = modifier
                    .clip(RoundedCornerShape(22.dp))
                    .then(
                        if (highlighted) Modifier.background(colors.glassStrong) else Modifier,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(
                    app = app,
                    appRepository = appRepository,
                    size = iconSizeDp.dp,
                    showLabel = state.prefs.showIconLabels,
                    labelColor = colors.onWallpaper,
                    shadowedLabel = true,
                    iconPackKey = state.prefs.iconPackPackage,
                    dimmed = state.editMode && selected,
                    onClick = {
                        if (state.editMode) actions.onToggleAppSelection(app.appKey) else actions.onOpenApp(app.appKey)
                    },
                    onLongClick = {
                        if (state.editMode) actions.onOpenAppOptions(app) else actions.onEnterEditMode()
                    },
                )
                if (state.editMode) {
                    Row(
                        modifier = Modifier.align(Alignment.TopStart).padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface)
                                .clickable { actions.onRemoveItem(item.id) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove ${app.label} from Home",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }
            }
        }
        HomeItemType.FOLDER -> {
            val folderId = item.refId?.toLongOrNull() ?: return
            val folder = state.layout.folders[folderId] ?: return
            HomeFolderTile(
                folder = folder,
                apps = folder.appKeys.mapNotNull { state.appsByKey[it] },
                appRepository = appRepository,
                iconSizeDp = iconSizeDp,
                state = state,
                modifier = modifier,
                highlighted = highlighted,
                onClick = { actions.onOpenFolder(folder.id) },
                onLongClick = {
                    if (state.editMode) actions.onOpenFolder(folder.id) else actions.onEnterEditMode()
                },
                onRemove = { actions.onRemoveItem(item.id) },
            )
        }
        else -> Unit
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeFolderTile(
    folder: AppFolder,
    apps: List<InstalledApp>,
    appRepository: AppRepository,
    iconSizeDp: Float,
    state: HomeUiState,
    modifier: Modifier,
    highlighted: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = AndleTheme.colors
    val shape = RoundedCornerShape(percent = 28)
    val container = when (folder.style) {
        FolderStyle.GLASS -> colors.glassStrong
        FolderStyle.SOLID -> MaterialTheme.colorScheme.surface
        FolderStyle.OUTLINED -> Color.Transparent
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .then(if (highlighted) Modifier.background(colors.glass) else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(modifier = Modifier.size(iconSizeDp.dp), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(container)
                    .border(1.dp, colors.glassBorder, shape),
                contentAlignment = Alignment.Center,
            ) {
                val preview = apps.take(4)
                if (preview.isEmpty()) {
                    Text(
                        text = "Empty",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (folder.style == FolderStyle.SOLID) MaterialTheme.colorScheme.onSurfaceVariant else colors.onWallpaper,
                    )
                } else {
                    Column(
                        modifier = Modifier.padding(iconSizeDp.dp * 0.14f),
                        verticalArrangement = Arrangement.spacedBy(iconSizeDp.dp * 0.06f),
                    ) {
                        preview.chunked(2).forEach { rowApps ->
                            Row(horizontalArrangement = Arrangement.spacedBy(iconSizeDp.dp * 0.06f)) {
                                rowApps.forEach { app ->
                                    MiniFolderIcon(
                                        app = app,
                                        appRepository = appRepository,
                                        sizeDp = iconSizeDp * 0.34f,
                                        iconPackKey = state.prefs.iconPackPackage,
                                    )
                                }
                                if (rowApps.size == 1) Spacer(Modifier.size(iconSizeDp.dp * 0.34f))
                            }
                        }
                    }
                }
            }
            if (state.editMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable { onRemove() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Remove ${folder.name} folder",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
        if (state.prefs.showIconLabels) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = folder.name,
                style = MaterialTheme.typography.bodySmall.copy(
                    shadow = Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 1f), 6f),
                ),
                color = colors.onWallpaper,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun MiniFolderIcon(
    app: InstalledApp,
    appRepository: AppRepository,
    sizeDp: Float,
    iconPackKey: String,
) {
    val sizePx = with(LocalDensity.current) { sizeDp.dp.roundToPx() }
    val bitmap by produceState<ImageBitmap?>(initialValue = null, app.appKey, sizePx, iconPackKey) {
        value = withContext(Dispatchers.IO) { appRepository.iconFor(app.appKey, sizePx) }
    }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(percent = 28))
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = app.label.take(1).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
private fun WidgetChromeChip(label: String, onClick: () -> Unit, enabled: Boolean = true) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface.copy(alpha = if (enabled) 0.92f else 0.5f),
        contentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.45f),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
fun HomeDock(
    state: HomeUiState,
    appRepository: AppRepository,
    gridSpec: GridSpec,
    actions: HomeActions,
    modifier: Modifier = Modifier,
) {
    val colors = AndleTheme.colors
    val dockApps = state.layout.dock.mapNotNull { state.appsByKey[it.appKey] }
    val iconSize = (gridSpec.iconSizeDp - 2f).coerceIn(42f, 58f)
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        strong = true,
        shape = RoundedCornerShape(34.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (dockApps.isEmpty()) {
                Text(
                    text = "Your dock is empty. Long-press Home, then open an app's options to pin it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onWallpaper.copy(alpha = 0.9f),
                )
            }
            dockApps.forEach { app ->
                AppIcon(
                    app = app,
                    appRepository = appRepository,
                    size = iconSize.dp,
                    showLabel = state.prefs.dockShowLabels,
                    labelColor = colors.onWallpaper,
                    shadowedLabel = true,
                    iconPackKey = state.prefs.iconPackPackage,
                    dimmed = state.editMode,
                    onClick = {
                        if (state.editMode) {
                            actions.onOpenDockOptions(app)
                        } else {
                            actions.onOpenApp(app.appKey)
                        }
                    },
                    onLongClick = { actions.onOpenDockOptions(app) },
                )
            }
        }
    }
}

/**
 * Replaces the bottom dock while the Home screen is in edit mode: Wallpaper, Widgets and
 * Settings (Andle Settings, never Android Settings).
 */
@Composable
fun HomeEditDock(
    onWallpaper: () -> Unit,
    onWidgets: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(30.dp))
            .background(scheme.surfaceContainerHigh.copy(alpha = 0.94f))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EditDockOption(
            label = "Wallpaper",
            icon = AndleIcons.Palette,
            onClick = onWallpaper,
            modifier = Modifier.weight(1f),
        )
        EditDockOption(
            label = "Widgets",
            icon = AndleIcons.Widgets,
            onClick = onWidgets,
            modifier = Modifier.weight(1f),
        )
        EditDockOption(
            label = "Settings",
            icon = AndleIcons.Controls,
            onClick = onSettings,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun EditDockOption(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(scheme.primary.copy(alpha = 0.14f))
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(2.dp))
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = scheme.onSurface, maxLines = 1)
    }
}

@Composable
fun PageIndicator(
    count: Int,
    current: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit = {},
) {
    if (count <= 1) return
    val tint = AndleTheme.colors.onWallpaper
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        repeat(count) { index ->
            Box(
                modifier = Modifier
                    .size(if (index == current) 8.dp else 6.dp)
                    .clip(CircleShape)
                    .background(if (index == current) tint else tint.copy(alpha = 0.42f))
                    .clickable { onSelect(index) },
            )
        }
    }
}

@Composable
fun HomeEditToolbar(
    state: HomeUiState,
    selectedKeys: Set<String>,
    actions: HomeActions,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToolbarChip("Done", actions.onExitEditMode, primary = true)
        ToolbarChip("Add app", actions.onOpenAddApp)
        ToolbarChip("Add widget", actions.onOpenWidgetPicker)
        if (selectedKeys.size >= 2) {
            ToolbarChip("New folder (${selectedKeys.size})", actions.onCreateFolder, primary = true)
        } else if (selectedKeys.size == 1) {
            ToolbarHint("Tap one more app to make a folder")
        }
        ToolbarChip("New page", actions.onAddPage)
        ToolbarChip("Manage pages", actions.onOpenPageManager)
    }
}

@Composable
private fun ToolbarHint(label: String) {
    val colors = AndleTheme.colors
    Surface(
        shape = RoundedCornerShape(50),
        color = colors.glass.copy(alpha = 0.6f),
        contentColor = colors.onWallpaper.copy(alpha = 0.9f),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
        )
    }
}

@Composable
private fun ToolbarChip(label: String, onClick: () -> Unit, primary: Boolean = false) {
    val colors = AndleTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (primary) MaterialTheme.colorScheme.primary else colors.glassStrong,
        contentColor = if (primary) MaterialTheme.colorScheme.onPrimary else colors.onWallpaper,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 10.dp),
        )
    }
}

