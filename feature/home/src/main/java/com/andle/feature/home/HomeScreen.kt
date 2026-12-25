package com.andle.feature.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andle.core.common.layout.GridMath
import com.andle.core.common.model.AppFolder
import com.andle.core.common.model.ClockStyle
import com.andle.core.common.model.HomeItemType
import com.andle.core.common.model.InstalledApp
import com.andle.core.common.model.NavigationMode
import com.andle.core.common.model.SmartStackStyle
import com.andle.core.common.model.WidgetRotation
import com.andle.core.designsystem.components.AndleIcons
import com.andle.core.designsystem.components.AndlePillButton
import com.andle.core.designsystem.components.GlassCard
import com.andle.core.designsystem.theme.AndleTheme
import com.andle.feature.applibrary.AppIcon
import com.andle.feature.notifications.NotificationShadePanel
import com.andle.feature.widgets.ClockDateWidget
import com.andle.feature.widgets.SmartStackConfig
import com.andle.feature.widgets.SmartStackWidget
import com.andle.feature.widgets.WeatherWidget
import com.andle.feature.widgets.WidgetPickerSheet
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    onOpenAppLibrary: () -> Unit,
    onOpenWeatherSettings: () -> Unit = onOpenSettings,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = AndleTheme.colors
    val scheme = MaterialTheme.colorScheme
    val appRepository = remember(viewModel) { viewModel.appRepository }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var shadeOpen by rememberSaveable { mutableStateOf(false) }
    var showRecents by rememberSaveable { mutableStateOf(false) }
    var showAddApp by remember { mutableStateOf(false) }
    var addToFolderId by remember { mutableStateOf<Long?>(null) }
    var showPageManager by remember { mutableStateOf(false) }
    var showSplit by remember { mutableStateOf(false) }
    var renameFolder by remember { mutableStateOf<AppFolder?>(null) }
    var optionsApp by remember { mutableStateOf<InstalledApp?>(null) }
    var dockOptionsApp by remember { mutableStateOf<InstalledApp?>(null) }
    var selectedKeys by remember { mutableStateOf(setOf<String>()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshRuntimeState()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.editMode) {
        if (!state.editMode) selectedKeys = emptySet()
    }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { state.pageCount.coerceAtLeast(1) })

    LaunchedEffect(state.pageCount) {
        val maxIndex = (state.pageCount - 1).coerceAtLeast(0)
        if (state.currentPage > maxIndex) {
            viewModel.onPageChanged(maxIndex)
            pagerState.scrollToPage(maxIndex)
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { page ->
            if (page != state.currentPage) viewModel.onPageChanged(page)
        }
    }

    LaunchedEffect(state.currentPage) {
        if (pagerState.currentPage != state.currentPage && state.currentPage in 0 until state.pageCount) {
            pagerState.animateScrollToPage(state.currentPage)
        }
    }

    BackHandler(enabled = shadeOpen) { shadeOpen = false }
    BackHandler(enabled = !shadeOpen && showRecents) { showRecents = false }
    BackHandler(enabled = !shadeOpen && !showRecents && state.openFolderId != null) { viewModel.closeFolder() }
    BackHandler(
        enabled = !shadeOpen && !showRecents && state.openFolderId == null && state.editMode,
    ) { viewModel.setEditMode(false) }

    val smartConfig = remember(
        state.prefs.smartStackRotation,
        state.prefs.smartStackShowClock,
        state.prefs.smartStackShowWeather,
        state.prefs.smartStackShowCalendar,
        state.prefs.smartStackShowBattery,
        state.prefs.smartStackStyle,
        state.prefs.smartStackOrder,
    ) {
        SmartStackConfig(
            rotationSeconds = WidgetRotation.fromKey(state.prefs.smartStackRotation).intervalSeconds,
            showClock = state.prefs.smartStackShowClock,
            showWeather = state.prefs.smartStackShowWeather,
            showCalendar = state.prefs.smartStackShowCalendar,
            showBattery = state.prefs.smartStackShowBattery,
            solid = state.prefs.smartStackStyle == SmartStackStyle.SOLID.name,
            order = state.prefs.smartStackOrder,
        )
    }

    val actions = HomeActions(
        onOpenApp = viewModel::launchApp,
        onOpenFolder = viewModel::openFolder,
        onEnterEditMode = { viewModel.setEditMode(true) },
        onExitEditMode = { viewModel.setEditMode(false) },
        onToggleAppSelection = { key ->
            selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
        },
        onCreateFolder = {
            val page = state.currentPageItems
            val keys = selectedKeys.toList()
            if (page != null && keys.size >= 2) {
                viewModel.createFolder(keys)
                selectedKeys = emptySet()
            }
        },
        onOpenAddApp = { showAddApp = true },
        onOpenWidgetPicker = viewModel::openWidgetPicker,
        onOpenPageManager = { showPageManager = true },
        onAddPage = viewModel::addPage,
        onRemoveItem = viewModel::removeItem,
        onRemoveWidget = viewModel::removeWidget,
        onResizeWidget = { itemId -> viewModel.toggleWidgetWidth(itemId, state.prefs.gridColumns) },
        onReorder = viewModel::reorderPage,
        onOpenAppOptions = { app -> optionsApp = app },
        onOpenDockOptions = { app -> dockOptionsApp = app },
    )

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to colors.wallpaperScrim.copy(alpha = 0.62f),
                        0.26f to colors.wallpaperScrim.copy(alpha = 0.14f),
                        0.68f to colors.wallpaperScrim.copy(alpha = 0.1f),
                        1f to colors.wallpaperScrim.copy(alpha = 0.66f),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            if (state.prefs.showStatusBar) {
                HomeStatusBar(
                    status = state.status,
                    prefs = state.prefs,
                    modifier = Modifier.padding(top = 2.dp),
                    onClick = { shadeOpen = true },
                )
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val containerWidth = maxWidth
                val threeButtonNav = NavigationMode.fromKey(state.prefs.navigationMode) == NavigationMode.THREE_BUTTON
                val showSuggestions = state.prefs.showSuggestionsRow && state.suggestions.isNotEmpty()
                val showSmartStack = state.prefs.showSmartStack && smartConfig.cardCount > 0
                val fixedHeight = 40.dp +
                    96.dp +
                    (if (showSmartStack) 122.dp else 0.dp) +
                    (if (showSuggestions) 86.dp else 0.dp) +
                    40.dp +
                    (if (threeButtonNav) 52.dp else 28.dp) +
                    (if (state.editMode) 58.dp else 0.dp) +
                    24.dp
                val availableWidthDp = (maxWidth - 24.dp).value.coerceAtLeast(200f)
                val availableHeightDp = (maxHeight - fixedHeight).value.coerceAtLeast(120f)
                val gridSpec = remember(
                    availableWidthDp,
                    availableHeightDp,
                    state.prefs.gridColumns,
                    state.prefs.gridRows,
                    state.prefs.iconSizeDp,
                    state.prefs.horizontalSpacing,
                    state.prefs.verticalSpacing,
                    state.prefs.showIconLabels,
                ) {
                    GridMath.gridSpec(
                        availableWidthDp = availableWidthDp,
                        availableHeightDp = availableHeightDp,
                        columns = state.prefs.gridColumns,
                        configuredRows = state.prefs.gridRows,
                        iconSizeDp = state.prefs.iconSizeDp,
                        horizontalSpacingDp = state.prefs.horizontalSpacing,
                        verticalSpacingDp = state.prefs.verticalSpacing,
                        showLabels = state.prefs.showIconLabels,
                        otherSectionsHeightDp = 0f,
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp)
                        .pointerInput(state.editMode, state.openFolderId, shadeOpen, showRecents) {
                            if (state.editMode || state.openFolderId != null || shadeOpen || showRecents) {
                                return@pointerInput
                            }
                            var total = 0f
                            var startY = 0f
                            detectVerticalDragGestures(
                                onDragStart = { offset ->
                                    total = 0f
                                    startY = offset.y
                                },
                                onVerticalDrag = { change, amount ->
                                    total += amount
                                    change.consume()
                                },
                                onDragEnd = {
                                    if (total < -90f) {
                                        onOpenAppLibrary()
                                    } else if (total > 90f && startY < 260f) {
                                        shadeOpen = true
                                    }
                                    total = 0f
                                },
                                onDragCancel = { total = 0f },
                            )
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(96.dp)
                            .padding(top = 2.dp, start = 6.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ClockDateWidget(
                            status = state.status,
                            style = ClockStyle.fromKey(state.prefs.clockStyle),
                            modifier = Modifier.weight(1f),
                        )
                        if (state.prefs.weatherEnabled && availableWidthForWeather(containerWidth)) {
                            Spacer(Modifier.width(8.dp))
                            WeatherWidget(
                                snapshot = state.weather,
                                city = state.prefs.weatherCity,
                                modifier = Modifier.width(136.dp).height(84.dp),
                                onSetCity = onOpenWeatherSettings,
                            )
                        }
                    }

                    if (showSmartStack) {
                        Spacer(Modifier.height(4.dp))
                        SmartStackWidget(
                            status = state.status,
                            weather = state.weather,
                            config = smartConfig,
                            onOpenWeatherSettings = onOpenWeatherSettings,
                        )
                    }

                    if (showSuggestions) {
                        Spacer(Modifier.height(8.dp))
                        GlassCard(
                            modifier = Modifier.fillMaxWidth().height(84.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                state.suggestions.take(4).forEach { app ->
                                    AppIcon(
                                        app = app,
                                        appRepository = appRepository,
                                        size = 44.dp,
                                        showLabel = state.prefs.showIconLabels,
                                        labelColor = colors.onWallpaper,
                                        shadowedLabel = true,
                                        iconPackKey = state.prefs.iconPackPackage,
                                        onClick = { viewModel.launchApp(app.appKey) },
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .pointerInput(state.editMode) {
                                if (!state.editMode) {
                                    detectTapGestures(onLongPress = { viewModel.setEditMode(true) })
                                }
                            },
                    ) {
                        HomePager(
                            state = state,
                            gridSpec = gridSpec,
                            appRepository = appRepository,
                            widgetHostManager = viewModel.widgetHostManager,
                            actions = actions,
                            selectedKeys = selectedKeys,
                            pagerState = pagerState,
                        )
                        if (state.layout.pages.isEmpty()) {
                            Text(
                                text = "Preparing your home screen…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onWallpaper.copy(alpha = 0.9f),
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        PageIndicator(
                            count = state.pageCount,
                            current = state.currentPage,
                            onSelect = viewModel::onPageChanged,
                        )
                    }

                    if (state.editMode) {
                        HomeEditToolbar(
                            state = state,
                            selectedKeys = selectedKeys,
                            actions = actions,
                        )
                    }

                    HomeDock(
                        state = state,
                        appRepository = appRepository,
                        gridSpec = gridSpec,
                        actions = actions,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )

                    if (threeButtonNav) {
                        AndleNavBar(
                            onBack = {
                                when {
                                    shadeOpen -> shadeOpen = false
                                    showRecents -> showRecents = false
                                    state.openFolderId != null -> viewModel.closeFolder()
                                    state.editMode -> viewModel.setEditMode(false)
                                    else -> Unit
                                }
                            },
                            onHome = {
                                shadeOpen = false
                                showRecents = false
                                viewModel.closeFolder()
                                viewModel.setEditMode(false)
                                scope.launch { pagerState.animateScrollToPage(0) }
                            },
                            onRecents = { showRecents = true },
                        )
                    } else {
                        GestureHintBar()
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = shadeOpen,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                NotificationShadePanel(
                    status = state.status,
                    prefs = state.prefs,
                    onOpenSettings = {
                        shadeOpen = false
                        onOpenSettings()
                    },
                    modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
                )
                Surface(
                    onClick = { shadeOpen = false },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
                    shape = RoundedCornerShape(50),
                    color = scheme.primary,
                    contentColor = scheme.onPrimary,
                ) {
                    Text(
                        text = "Close panel",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
                    )
                }
            }
        }

        AnimatedVisibility(visible = state.openFolderId != null, modifier = Modifier.fillMaxSize()) {
            FolderOverlay(
                state = state,
                apps = state.openFolder?.appKeys?.mapNotNull { state.appsByKey[it] }.orEmpty(),
                appRepository = appRepository,
                actions = actions,
                onClose = viewModel::closeFolder,
                onRemoveApp = { key ->
                    state.openFolderId?.let { folderId -> viewModel.removeAppFromFolder(folderId, key) }
                },
                onAddApps = {
                    addToFolderId = state.openFolderId
                    showAddApp = true
                },
                onRename = { renameFolder = state.openFolder },
                onDeleteFolder = { state.openFolderId?.let(viewModel::deleteFolder) },
            )
        }

        if (showRecents) {
            RecentsOverlay(
                recents = state.recents,
                appRepository = appRepository,
                iconPackKey = state.prefs.iconPackPackage,
                hasUsageAccess = state.hasUsageAccess,
                onOpenApp = { key ->
                    showRecents = false
                    viewModel.launchApp(key)
                },
                onOpenUsageAccess = {
                    showRecents = false
                    onOpenSettings()
                },
                onClose = { showRecents = false },
            )
        }

        state.message?.let { message ->
            LaunchedEffect(message) {
                delay(2800)
                viewModel.consumeMessage()
            }
            Box(
                modifier = Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 104.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                MessagePill(message = message)
            }
        }
    }

    state.widgetPickerPageId?.let { pageId ->
        WidgetPickerSheet(
            pageId = pageId,
            columns = state.prefs.gridColumns,
            onDismiss = viewModel::closeWidgetPicker,
        )
    }

    if (showAddApp) {
        val folderId = addToFolderId
        if (folderId != null) {
            val existing = state.layout.folders[folderId]?.appKeys.orEmpty().toSet()
            AddAppsSheet(
                title = "Add apps to folder",
                apps = state.apps.filterNot { it.appKey in existing },
                appRepository = appRepository,
                iconPackKey = state.prefs.iconPackPackage,
                onPick = { app -> viewModel.addAppToFolder(folderId, app) },
                onDismiss = {
                    showAddApp = false
                    addToFolderId = null
                },
            )
        } else {
            val currentPageId = state.currentPageItems?.page?.id
            val onPage = state.currentPageItems?.items
                ?.filter { it.type == HomeItemType.APP }
                ?.mapNotNull { it.refId }
                ?.toSet()
                .orEmpty()
            AddAppsSheet(
                title = "Add apps to this page",
                apps = state.apps.filterNot { it.appKey in onPage },
                appRepository = appRepository,
                iconPackKey = state.prefs.iconPackPackage,
                onPick = { app -> if (currentPageId != null) viewModel.addAppToHome(app) },
                onDismiss = { showAddApp = false },
            )
        }
    }

    if (showPageManager) {
        PageManagerSheet(
            pages = state.layout.pages,
            currentPage = state.currentPage,
            onSelect = viewModel::onPageChanged,
            onAdd = viewModel::addPage,
            onRemove = viewModel::removePage,
            onMove = viewModel::movePage,
            onDismiss = { showPageManager = false },
        )
    }

    if (showSplit) {
        SplitScreenSheet(
            apps = state.apps,
            appRepository = appRepository,
            iconPackKey = state.prefs.iconPackPackage,
            onStart = viewModel::startSplitScreen,
            onDismiss = { showSplit = false },
        )
    }

    renameFolder?.let { folder ->
        RenameDialog(
            title = "Rename folder",
            initial = folder.name,
            confirmLabel = "Rename",
            onConfirm = { newName -> viewModel.renameFolder(folder.id, newName) },
            onDismiss = { renameFolder = null },
        )
    }

    optionsApp?.let { app ->
        val layout = state.layout
        val onHome = layout.pages.any { page -> page.items.any { it.type == HomeItemType.APP && it.refId == app.appKey } }
        val inDock = layout.dock.any { it.appKey == app.appKey }
        val onHomeFolders = layout.pages.filter { page -> page.items.any { it.type == HomeItemType.APP && it.refId == app.appKey } }
        val options = buildList {
            add(AppOption(label = "Open", icon = Icons.Rounded.PlayArrow) { viewModel.launchApp(app.appKey) })
            if (!onHome) {
                add(AppOption(label = "Add to Home", icon = Icons.Rounded.Add) { viewModel.addAppToHome(app) })
            }
            if (inDock) {
                add(AppOption(label = "Remove from dock", icon = Icons.Rounded.Delete) { viewModel.removeFromDock(app.appKey) })
            } else {
                add(AppOption(label = "Add to dock", icon = Icons.Rounded.Add) { viewModel.addToDock(app) })
            }
            if (state.pageCount > 1) {
                layout.pages.forEachIndexed { index, page ->
                    val item = page.items.firstOrNull { it.type == HomeItemType.APP && it.refId == app.appKey }
                    val targetPageId = state.currentPageItems?.page?.id
                    if (item != null && index != state.currentPage && targetPageId != null) {
                        add(
                            AppOption(label = "Move to page ${state.currentPage + 1}", icon = AndleIcons.Grid) {
                                viewModel.moveItemToPage(item.id, targetPageId)
                            },
                        )
                    }
                }
            }
            if (onHome || onHomeFolders.isNotEmpty()) {
                add(
                    AppOption(label = "Remove from Home", icon = Icons.Rounded.Delete, destructive = true) {
                        viewModel.removeFromHome(app.appKey)
                    },
                )
            }
            add(AppOption(label = "App info", icon = Icons.Rounded.Info) { viewModel.openAppInfo(app) })
            if (!app.isSystem && app.packageName != appRepository.packageName) {
                add(AppOption(label = "Uninstall", icon = Icons.Rounded.Delete, destructive = true) { viewModel.uninstallApp(app) })
            }
            add(AppOption(label = "Split screen…", icon = AndleIcons.Grid) { showSplit = true })
        }
        AppOptionsSheet(
            app = app,
            appRepository = appRepository,
            iconPackKey = state.prefs.iconPackPackage,
            options = options,
            onDismiss = { optionsApp = null },
        )
    }

    dockOptionsApp?.let { app ->
        val options = listOf(
            AppOption(label = "Open", icon = Icons.Rounded.PlayArrow) { viewModel.launchApp(app.appKey) },
            AppOption(label = "Remove from dock", icon = Icons.Rounded.Delete, destructive = true) {
                viewModel.removeFromDock(app.appKey)
            },
            AppOption(label = "App info", icon = Icons.Rounded.Info) { viewModel.openAppInfo(app) },
        )
        AppOptionsSheet(
            app = app,
            appRepository = appRepository,
            iconPackKey = state.prefs.iconPackPackage,
            options = options,
            onDismiss = { dockOptionsApp = null },
        )
    }
}

private fun availableWidthForWeather(width: androidx.compose.ui.unit.Dp): Boolean = width >= 300.dp
