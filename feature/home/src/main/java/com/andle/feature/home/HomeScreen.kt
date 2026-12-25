package com.andle.feature.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andle.core.common.gestures.BackAction
import com.andle.core.common.gestures.GestureContext
import com.andle.core.common.gestures.HomeGesture
import com.andle.core.common.gestures.HomeGestureInterpreter
import com.andle.core.common.layout.GridMath
import com.andle.core.common.model.AppFolder
import com.andle.core.common.model.ClockStyle
import com.andle.core.common.model.DockSide
import com.andle.core.common.model.HomeItemType
import com.andle.core.common.model.InstalledApp
import com.andle.core.common.model.SmartStackStyle
import com.andle.core.common.model.WidgetRotation
import com.andle.core.designsystem.components.AndleIcons
import com.andle.core.designsystem.components.AndlePillButton
import com.andle.core.designsystem.components.GlassCard
import com.andle.core.designsystem.theme.AndleMotion
import com.andle.core.designsystem.theme.AndleTheme
import com.andle.core.designsystem.theme.LocalMotionScale
import com.andle.feature.applibrary.AppIcon
import com.andle.feature.notifications.ControlCentrePanel
import com.andle.feature.notifications.NotificationCentrePanel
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

    // Which Andle panel is open. Notification Centre and Control Centre are independent panels.
    var panel by rememberSaveable { mutableStateOf<HomePanel?>(null) }
    val shadeOpen = panel != null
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

    val motionScale = LocalMotionScale.current
    val density = LocalDensity.current
    val gestureContext = GestureContext(
        currentPage = state.currentPage,
        panelOpen = panel != null,
        folderOpen = state.openFolderId != null,
        editMode = state.editMode,
    )
    val goHome: () -> Unit = {
        panel = null
        viewModel.closeFolder()
        viewModel.setEditMode(false)
        selectedKeys = emptySet()
        viewModel.onPageChanged(0)
        scope.launch { pagerState.animateScrollToPage(0, animationSpec = tween(AndleMotion.millis(240, motionScale))) }
    }
    val handleBack: () -> Unit = {
        when (HomeGestureInterpreter.backAction(gestureContext)) {
            BackAction.CLOSE_PANEL -> panel = null
            BackAction.CLOSE_FOLDER -> viewModel.closeFolder()
            BackAction.EXIT_EDIT -> {
                viewModel.setEditMode(false)
                selectedKeys = emptySet()
            }
            BackAction.GO_HOME_PAGE -> {
                viewModel.onPageChanged(0)
                scope.launch { pagerState.animateScrollToPage(0) }
            }
            BackAction.NONE -> Unit
        }
    }
    val handleGesture: (HomeGesture) -> Unit = { gesture ->
        when (gesture) {
            HomeGesture.OPEN_NOTIFICATION_CENTRE -> panel = HomePanel.NOTIFICATIONS
            HomeGesture.OPEN_CONTROL_CENTRE -> panel = HomePanel.CONTROL
            HomeGesture.GO_HOME -> goHome()
            HomeGesture.OPEN_APP_LIBRARY -> onOpenAppLibrary()
            HomeGesture.NONE -> Unit
        }
    }
    val currentOnGesture by rememberUpdatedState(handleGesture)

    // Home always consumes Android's Back: it closes Andle's top layer, and otherwise does nothing
    // so the launcher never exits to another app. System navigation itself belongs to Android.
    BackHandler(enabled = true) { handleBack() }

    val swipeUpThresholdPx = with(density) { HomeGestureInterpreter.SWIPE_UP_THRESHOLD_DP.dp.toPx() }
    val panelStartZonePx = with(density) { HomeGestureInterpreter.PANEL_START_ZONE_DP.dp.toPx() }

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
        onResizeWidgetHeight = viewModel::toggleWidgetHeight,
        onMoveWidget = viewModel::moveWidget,
        onReorder = viewModel::reorderPage,
        onOpenAppOptions = { app -> optionsApp = app },
        onOpenDockOptions = { app -> dockOptionsApp = app },
    )

    Box(
        modifier = modifier.fillMaxSize(),
    ) {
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
                    notificationCount = state.notificationCount,
                    onOpenNotifications = { panel = HomePanel.NOTIFICATIONS },
                    onOpenControlCentre = { panel = HomePanel.CONTROL },
                    modifier = Modifier.padding(top = 2.dp),
                )
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val containerWidth = maxWidth
                val halfWidthPx = with(density) { containerWidth.toPx() } / 2f
                val showSuggestions = state.prefs.showSuggestionsRow && state.suggestions.isNotEmpty()
                val showSmartStack = state.prefs.showSmartStack && smartConfig.cardCount > 0
                val fixedHeight = 40.dp +
                    96.dp +
                    (if (showSmartStack) 122.dp else 0.dp) +
                    (if (showSuggestions) 86.dp else 0.dp) +
                    40.dp +
                    28.dp +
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
                        .pointerInput(gestureContext, swipeUpThresholdPx, panelStartZonePx, halfWidthPx) {
                            if (gestureContext.folderOpen || gestureContext.panelOpen || gestureContext.editMode) {
                                return@pointerInput
                            }
                            val ctx = gestureContext
                            var total = 0f
                            var startY = 0f
                            var startX = 0f
                            detectVerticalDragGestures(
                                onDragStart = { offset ->
                                    total = 0f
                                    startY = offset.y
                                    startX = offset.x
                                },
                                onVerticalDrag = { change, amount ->
                                    total += amount
                                    change.consume()
                                },
                                onDragEnd = {
                                    if (total < 0f) {
                                        currentOnGesture(
                                            HomeGestureInterpreter.onSwipeUp(
                                                context = ctx,
                                                distanceDp = (-total) / density.density,
                                            ),
                                        )
                                    } else if (total > 0f) {
                                        currentOnGesture(
                                            HomeGestureInterpreter.onSwipeDown(
                                                context = ctx,
                                                startYDp = startY / density.density,
                                                distanceDp = total / density.density,
                                                fromRightHalf = startX >= halfWidthPx,
                                            ),
                                        )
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

                    AnimatedVisibility(
                        visible = state.editMode,
                        enter = expandVertically(tween(AndleMotion.millis(180, motionScale))) +
                            fadeIn(tween(AndleMotion.millis(160, motionScale))),
                        exit = shrinkVertically(tween(AndleMotion.millis(160, motionScale))) +
                            fadeOut(tween(AndleMotion.millis(120, motionScale))),
                    ) {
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

                    // Android's system navigation stays in charge: Andle draws no Back, Home or
                    // Recents controls and no gesture hint of its own.
                }
            }
        }

        AnimatedVisibility(
            visible = shadeOpen,
            enter = slideInVertically(
                animationSpec = tween(AndleMotion.millis(240, motionScale)),
                initialOffsetY = { -it },
            ) + fadeIn(tween(AndleMotion.millis(180, motionScale))),
            exit = slideOutVertically(
                animationSpec = tween(AndleMotion.millis(200, motionScale)),
                targetOffsetY = { -it },
            ) + fadeOut(tween(AndleMotion.millis(140, motionScale))),
            modifier = Modifier.fillMaxSize(),
        ) {
            when (panel) {
                HomePanel.NOTIFICATIONS -> NotificationCentrePanel(
                    prefs = state.prefs,
                    onOpenControlCentre = { panel = HomePanel.CONTROL },
                    onOpenSettings = {
                        panel = null
                        onOpenSettings()
                    },
                    onClose = { panel = null },
                    modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
                )
                HomePanel.CONTROL -> ControlCentrePanel(
                    notificationCount = state.notificationCount,
                    onOpenNotifications = { panel = HomePanel.NOTIFICATIONS },
                    onOpenSettings = {
                        panel = null
                        onOpenSettings()
                    },
                    onClose = { panel = null },
                    modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
                )
                null -> Unit
            }
        }

        AnimatedVisibility(
            visible = state.openFolderId != null,
            enter = fadeIn(tween(AndleMotion.millis(160, motionScale))) +
                scaleIn(tween(AndleMotion.millis(200, motionScale)), initialScale = 0.92f),
            exit = fadeOut(tween(AndleMotion.millis(120, motionScale))) +
                scaleOut(tween(AndleMotion.millis(160, motionScale)), targetScale = 0.94f),
            modifier = Modifier.fillMaxSize(),
        ) {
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
            checkSupport = viewModel::splitCapability,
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

/** The two independent panels the Home screen can show. */
private enum class HomePanel { NOTIFICATIONS, CONTROL }
