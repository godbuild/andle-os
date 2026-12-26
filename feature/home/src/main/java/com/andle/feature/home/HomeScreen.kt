package com.andle.feature.home

import android.graphics.Bitmap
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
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
import com.andle.core.common.model.HomeItemType
import com.andle.core.common.model.InstalledApp
import com.andle.core.common.model.SmartStackStyle
import com.andle.core.common.model.WidgetRotation
import com.andle.core.designsystem.components.AndleIcons
import com.andle.core.designsystem.components.GlassCard
import com.andle.core.designsystem.theme.AndleMotion
import com.andle.core.designsystem.theme.AndleTheme
import com.andle.core.designsystem.theme.LocalMotionScale
import com.andle.feature.categories.AppIcon
import com.andle.feature.categories.CategoriesScreen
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
    onOpenCategories: () -> Unit,
    onOpenConceal: () -> Unit = onOpenSettings,
    onOpenWallpaper: () -> Unit = onOpenSettings,
    onOpenWeatherSettings: () -> Unit = onOpenSettings,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = AndleTheme.colors
    val appRepository = remember(viewModel) { viewModel.appRepository }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val motionScale = LocalMotionScale.current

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

    val density = LocalDensity.current
    val gestureContext = GestureContext(
        currentPage = state.currentPage,
        panelOpen = false,
        folderOpen = state.openFolderId != null,
        editMode = state.editMode,
        drawerOpen = state.drawerOpen,
    )
    val latestGestureContext by rememberUpdatedState(gestureContext)
    val goHome: () -> Unit = {
        viewModel.closeFolder()
        viewModel.setEditMode(false)
        selectedKeys = emptySet()
        viewModel.onPageChanged(0)
        scope.launch { pagerState.animateScrollToPage(0, animationSpec = tween(AndleMotion.millis(240, motionScale))) }
    }
    val handleBack: () -> Unit = {
        when (HomeGestureInterpreter.backAction(gestureContext)) {
            BackAction.CLOSE_DRAWER -> viewModel.closeAppDrawer()
            BackAction.CLOSE_PANEL -> Unit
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
            HomeGesture.GO_HOME -> goHome()
            // Swiping up on the first page raises the app drawer, as in 1.2.2.
            HomeGesture.OPEN_APP_DRAWER -> viewModel.openAppDrawer()
            HomeGesture.NONE -> Unit
        }
    }
    val currentOnGesture by rememberUpdatedState(handleGesture)
    val currentOnConceal by rememberUpdatedState(onOpenConceal)

    // Home always consumes Android's Back: it closes Andle's top layer, and otherwise does nothing
    // so the launcher never exits to another app. System navigation itself belongs to Android.
    BackHandler(enabled = true) { handleBack() }

    val smartConfig = remember(
        state.prefs.smartStackRotation,
        state.prefs.smartStackShowClock,
        state.prefs.smartStackShowWeather,
        state.prefs.smartStackShowCalendar,
        state.prefs.smartStackShowBattery,
        state.prefs.smartStackStyle,
        state.prefs.smartStackOrder,
        state.prefs.smartStackWidgets,
    ) {
        SmartStackConfig(
            rotationSeconds = WidgetRotation.fromKey(state.prefs.smartStackRotation).intervalSeconds,
            showClock = state.prefs.smartStackShowClock,
            showWeather = state.prefs.smartStackShowWeather,
            showCalendar = state.prefs.smartStackShowCalendar,
            showBattery = state.prefs.smartStackShowBattery,
            solid = state.prefs.smartStackStyle == SmartStackStyle.SOLID.name,
            order = state.prefs.smartStackOrder,
            widgetIds = com.andle.core.data.prefs.decodeWidgetIdList(state.prefs.smartStackWidgets),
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
            val keys = selectedKeys.toList()
            if (state.currentPageItems != null && keys.size >= 2) {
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

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val screenWidthPx = with(density) { maxWidth.toPx() }.toInt()
        val screenHeightPx = with(density) { maxHeight.toPx() }.toInt()

        // In-app wallpaper (built-in, custom or the blurred depth background).
        val backgroundLayer = state.wallpaper.depthBackground ?: state.wallpaper.background
        if (backgroundLayer != null) {
            Image(
                bitmap = backgroundLayer.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to colors.wallpaperScrim.copy(alpha = if (backgroundLayer != null) 0.44f else 0.62f),
                        0.26f to colors.wallpaperScrim.copy(alpha = if (backgroundLayer != null) 0.08f else 0.14f),
                        0.68f to colors.wallpaperScrim.copy(alpha = if (backgroundLayer != null) 0.08f else 0.1f),
                        1f to colors.wallpaperScrim.copy(alpha = if (backgroundLayer != null) 0.52f else 0.66f),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val showSuggestions = state.prefs.showSuggestionsRow && state.suggestions.isNotEmpty()
                val showSmartStack = state.prefs.showSmartStack && smartConfig.cardCount > 0
                // The main page carries the clock, Smart Stack and suggestions above its icons;
                // the app pages have that whole height for their grid, so they fit more rows.
                val headerHeight = 40.dp +
                    96.dp +
                    (if (showSmartStack) 122.dp else 0.dp) +
                    (if (showSuggestions) 86.dp else 0.dp)
                val baseHeight = 40.dp +
                    40.dp +
                    28.dp +
                    (if (state.editMode) 58.dp else 0.dp) +
                    24.dp
                val availableWidthDp = (maxWidth - 24.dp).value.coerceAtLeast(200f)
                val availableHeightDp = (maxHeight - baseHeight - headerHeight).value.coerceAtLeast(120f)
                val appsAvailableHeightDp = (maxHeight - baseHeight).value.coerceAtLeast(120f)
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
                val appsGridSpec = remember(
                    availableWidthDp,
                    appsAvailableHeightDp,
                    state.prefs.gridColumns,
                    state.prefs.gridRows,
                    state.prefs.iconSizeDp,
                    state.prefs.horizontalSpacing,
                    state.prefs.verticalSpacing,
                    state.prefs.showIconLabels,
                ) {
                    GridMath.gridSpec(
                        availableWidthDp = availableWidthDp,
                        availableHeightDp = appsAvailableHeightDp,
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
                        .pointerInput(state.editMode, state.openFolderId != null, state.drawerOpen) {
                            if (state.editMode || state.openFolderId != null || state.drawerOpen) return@pointerInput
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val startX = down.position.x
                                val startY = down.position.y
                                var x = startX
                                var y = startY
                                var pointers = 1
                                var takenByChild = false
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break
                                    // The pager, the Smart Stack, a hosted widget or a folder drag
                                    // consumed this gesture: it is theirs, not a Home swipe.
                                    if (event.changes.any { it.isConsumed }) {
                                        takenByChild = true
                                        break
                                    }
                                    pointers = maxOf(pointers, pressed.size)
                                    val primary = pressed.firstOrNull { it.id == down.id } ?: pressed.first()
                                    x = primary.position.x
                                    y = primary.position.y
                                }
                                if (takenByChild) return@awaitEachGesture
                                val pxPerDp = 1f / density.density
                                val upwardDp = (startY - y) * pxPerDp
                                val sidewaysDp = kotlin.math.abs(x - startX) * pxPerDp
                                if (!HomeGestureInterpreter.isUpwardSwipe(upwardDp, sidewaysDp)) {
                                    return@awaitEachGesture
                                }
                                if (pointers >= 2) {
                                    // Two-finger upward swipe opens Conceal.
                                    if (HomeGestureInterpreter.isConcealSwipe(pointers, upwardDp)) {
                                        currentOnConceal()
                                    }
                                } else {
                                    currentOnGesture(HomeGestureInterpreter.onSwipeUp(latestGestureContext, upwardDp))
                                }
                            }
                        }
                        .padding(horizontal = 12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(top = 2.dp)
                            .pointerInput(state.editMode, state.isOnCategoriesPage) {
                                if (!state.editMode && !state.isOnCategoriesPage) {
                                    detectTapGestures(onLongPress = { viewModel.setEditMode(true) })
                                }
                            },
                    ) {
                        HomePager(
                            state = state,
                            gridSpec = gridSpec,
                            appsGridSpec = appsGridSpec,
                            appRepository = appRepository,
                            widgetHostManager = viewModel.widgetHostManager,
                            actions = actions,
                            selectedKeys = selectedKeys,
                            pagerState = pagerState,
                            header = {
                                HomeMainHeader(
                                    state = state,
                                    smartConfig = smartConfig,
                                    appRepository = appRepository,
                                    widgetHostManager = viewModel.widgetHostManager,
                                    depthForeground = state.wallpaper.depthForeground,
                                    screenWidthPx = screenWidthPx,
                                    screenHeightPx = screenHeightPx,
                                    onOpenWeatherSettings = onOpenWeatherSettings,
                                    onLaunchApp = viewModel::launchApp,
                                )
                            },
                            categoriesContent = {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    CategoriesScreen(onBack = onOpenCategories, embedded = true)
                                }
                            },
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

                    if (state.editMode) {
                        // Editing replaces the dock with Wallpaper, Widgets and Settings.
                        HomeEditDock(
                            onWallpaper = onOpenWallpaper,
                            onWidgets = viewModel::openWidgetPicker,
                            onSettings = onOpenSettings,
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                    } else {
                        HomeDock(
                            state = state,
                            appRepository = appRepository,
                            gridSpec = gridSpec,
                            actions = actions,
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = state.drawerOpen,
            enter = fadeIn(tween(AndleMotion.millis(180, motionScale))),
            exit = fadeOut(tween(AndleMotion.millis(160, motionScale))),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = "Close app drawer",
                        onClick = viewModel::closeAppDrawer,
                    ),
            )
        }
        AnimatedVisibility(
            visible = state.drawerOpen,
            enter = slideInVertically(tween(AndleMotion.millis(280, motionScale))) { it },
            exit = slideOutVertically(tween(AndleMotion.millis(220, motionScale))) { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            AppDrawer(onDismiss = viewModel::closeAppDrawer)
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
                apps = state.visibleApps.filterNot { it.appKey in existing },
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
                apps = state.visibleApps.filterNot { it.appKey in onPage },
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
            if (state.editMode) {
                val selected = app.appKey in selectedKeys
                add(
                    AppOption(
                        label = if (selected) "Unselect for folder" else "Select for new folder",
                        icon = AndleIcons.Folder,
                    ) {
                        selectedKeys = if (selected) selectedKeys - app.appKey else selectedKeys + app.appKey
                    },
                )
            }
            if (!onHome) {
                add(AppOption(label = "Add to Home", icon = Icons.Rounded.Add) { viewModel.addAppToHome(app) })
            }
            if (inDock) {
                add(AppOption(label = "Remove from dock", icon = Icons.Rounded.Delete) { viewModel.removeFromDock(app.appKey) })
            } else {
                add(AppOption(label = "Add to dock", icon = Icons.Rounded.Add) { viewModel.addToDock(app) })
            }
            if (state.layout.pages.size > 1) {
                layout.pages.forEachIndexed { index, page ->
                    val item = page.items.firstOrNull { it.type == HomeItemType.APP && it.refId == app.appKey }
                    val targetPageId = state.currentPageItems?.page?.id
                    if (item != null && index != state.currentPage && targetPageId != null) {
                        add(
                            AppOption(label = "Move to page ${index + 1}", icon = AndleIcons.Grid) {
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
            add(AppOption(label = "Hide app", icon = AndleIcons.EyeOff) { viewModel.hideApp(app) })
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

/**
 * Page 1 content: the two primary widgets (clock and weather), the Smart Stack, suggestions and
 * — when a depth-effect wallpaper is active — the subject layer drawn over the clock.
 */
@Composable
private fun HomeMainHeader(
    state: HomeUiState,
    smartConfig: SmartStackConfig,
    appRepository: com.andle.platform.apps.AppRepository,
    widgetHostManager: com.andle.platform.widgets.WidgetHostManager,
    depthForeground: Bitmap?,
    screenWidthPx: Int,
    screenHeightPx: Int,
    onOpenWeatherSettings: () -> Unit,
    onLaunchApp: (String) -> Unit,
) {
    val colors = AndleTheme.colors
    val density = LocalDensity.current
    val showSuggestions = state.prefs.showSuggestionsRow && state.suggestions.isNotEmpty()
    val showSmartStack = state.prefs.showSmartStack && smartConfig.cardCount > 0

    Column(modifier = Modifier.fillMaxWidth()) {
        var headerTopPx by remember { mutableStateOf(0) }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
                .clipToBounds()
                .onGloballyPositioned { coordinates -> headerTopPx = coordinates.positionInRoot().y.toInt() },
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
                if (state.prefs.weatherEnabled) {
                    Spacer(Modifier.width(8.dp))
                    WeatherWidget(
                        snapshot = state.weather,
                        city = state.prefs.weatherCity,
                        modifier = Modifier.width(136.dp).height(84.dp),
                        onSetCity = onOpenWeatherSettings,
                    )
                }
            }
            if (depthForeground != null && headerTopPx > 0) {
                // The subject is drawn over the clock layer while it sits inside the header band,
                // so it overlaps the clock without covering the app icons below. The full-screen
                // image is shifted up by the header's window position so its pixels line up with
                // the background layer exactly.
                val shift = headerTopPx
                Image(
                    bitmap = depthForeground.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .requiredSize(
                            with(density) { screenWidthPx.toDp() },
                            with(density) { screenHeightPx.toDp() },
                        )
                        .wrapOffset { IntOffset(0, -shift) },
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
                widgetHostManager = widgetHostManager,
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
                            onClick = { onLaunchApp(app.appKey) },
                        )
                    }
                }
            }
        }
    }
}

private fun Modifier.wrapOffset(offset: () -> IntOffset): Modifier =
    this.then(Modifier.offset { offset() })
