package com.andle.feature.home

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andle.core.common.model.AppCategory
import com.andle.core.common.model.InstalledApp
import com.andle.core.designsystem.components.AndleCard
import com.andle.core.designsystem.components.AndleCircleIconButton
import com.andle.core.designsystem.components.AndleDivider
import com.andle.core.designsystem.components.AndleFilterChip
import com.andle.core.designsystem.components.AndleIcons
import com.andle.core.designsystem.components.AndleInfoNote
import com.andle.core.designsystem.components.AndlePillButton
import com.andle.core.designsystem.components.AndleSectionHeader
import com.andle.core.designsystem.theme.AndleTheme
import com.andle.platform.apps.AppRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The swipe-up app drawer — the 1.2.2 App Library, shown as a panel that rises from the bottom
 * over Home. It lists every visible app A–Z with the A–Z rail, category cards, recently used,
 * suggestions and the search field at the bottom. Swipe the grabber down, tap above the panel
 * or press Back to close it.
 */
@Composable
fun AppDrawer(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AppDrawerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.messages.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var actionApp by remember { mutableStateOf<InstalledApp?>(null) }
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var dragY by remember { mutableFloatStateOf(0f) }
    val dismissThresholdPx = with(density) { 96.dp.toPx() }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshUsage()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.reset()
        }
    }

    LaunchedEffect(message) {
        if (message != null) {
            delay(2400)
            viewModel.consumeMessage()
        }
    }

    val dismiss = {
        dragY = 0f
        onDismiss()
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight(0.94f)
            .offset { IntOffset(0, dragY.roundToInt()) }
            // Swallows touches on empty drawer space so the Home pager underneath never scrolls
            // behind the drawer; children still receive their own taps and drags untouched.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent()
                }
            },
        color = scheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        shadowElevation = 12.dp,
    ) {
        Column(modifier = Modifier.fillMaxSize().imePadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                dragY = (dragY + dragAmount).coerceAtLeast(0f)
                            },
                            onDragEnd = {
                                if (dragY > dismissThresholdPx) {
                                    dismiss()
                                } else {
                                    scope.launch {
                                        animate(initialValue = dragY, targetValue = 0f, animationSpec = tween(180)) { value, _ ->
                                            dragY = value
                                        }
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    animate(initialValue = dragY, targetValue = 0f, animationSpec = tween(180)) { value, _ ->
                                        dragY = value
                                    }
                                }
                            },
                        )
                    }
                    .padding(horizontal = 14.dp)
                    .padding(top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AndleCircleIconButton(
                    icon = if (state.selectedCategory != null) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Rounded.Close,
                    contentDescription = if (state.selectedCategory != null) "Back to all apps" else "Close app drawer",
                    onClick = {
                        if (state.selectedCategory != null) viewModel.closeCategory() else dismiss()
                    },
                    containerColor = scheme.surfaceContainerHigh,
                    iconTint = scheme.onSurface,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = state.selectedCategory?.displayName ?: "Apps",
                        style = MaterialTheme.typography.headlineSmall,
                        color = scheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when {
                            state.query.isNotBlank() -> "${state.searchResults.size} results for \"${state.query.trim()}\""
                            state.selectedCategory != null -> "${state.categoryApps.size} apps"
                            else -> "${state.totalApps} apps · sorted A–Z"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(scheme.onSurfaceVariant.copy(alpha = 0.35f))
                        .semantics { contentDescription = "Drag down to close the app drawer" },
                )
            }
            message?.let { text ->
                AndleInfoNote(text = text, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    state.query.isNotBlank() -> DrawerSearchResults(
                        results = state.searchResults,
                        viewModel = viewModel,
                        iconPackKey = state.prefs.iconPackPackage,
                        onLaunch = { app ->
                            viewModel.launch(app)
                            dismiss()
                        },
                        onLongPress = { actionApp = it },
                    )
                    state.selectedCategory != null -> DrawerCategoryDetail(
                        state = state,
                        viewModel = viewModel,
                        onLaunch = { app ->
                            viewModel.launch(app)
                            dismiss()
                        },
                        onLongPress = { actionApp = it },
                    )
                    else -> DrawerHomeContent(
                        state = state,
                        viewModel = viewModel,
                        onLaunch = { app ->
                            viewModel.launch(app)
                            dismiss()
                        },
                        onLongPress = { actionApp = it },
                    )
                }
            }
            DrawerSearchBar(
                query = state.query,
                onQueryChange = viewModel::setQuery,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
            )
        }
    }

    actionApp?.let { app ->
        DrawerAppActionSheet(
            app = app,
            currentCategory = state.corrections[app.packageName] ?: app.category,
            hasCorrection = state.corrections.containsKey(app.packageName),
            viewModel = viewModel,
            onDismiss = { actionApp = null },
        )
    }
}

@Composable
private fun DrawerSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .background(scheme.background)
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AndleDivider()
        DrawerSearchField(
            query = query,
            onQueryChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DrawerSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
        cursorBrush = SolidColor(scheme.primary),
        modifier = modifier,
    ) { innerTextField ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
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
                innerTextField()
            }
            if (query.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear search",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .clickable { onQueryChange("") },
                )
            }
        }
    }
}

@Composable
private fun DrawerHomeContent(
    state: AppDrawerUiState,
    viewModel: AppDrawerViewModel,
    onLaunch: (InstalledApp) -> Unit,
    onLongPress: (InstalledApp) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val iconPack = state.prefs.iconPackPackage
    val rows = remember(state) { buildDrawerRows(state) }
    val letterMap = remember(rows) { drawerLetterIndex(rows) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = if (letterMap.isNotEmpty()) 32.dp else 16.dp,
                top = 4.dp,
                bottom = 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(rows, key = { index, _ -> "drawer-row-$index" }) { _, row ->
                when (row) {
                    is DrawerRow.Header -> AndleSectionHeader(title = row.title, subtitle = row.subtitle)
                    is DrawerRow.AppGrid -> AppGridRow(
                        apps = row.apps,
                        appRepository = viewModel.appRepository,
                        iconPackKey = iconPack,
                        onAppClick = onLaunch,
                        onAppLongClick = onLongPress,
                    )
                    is DrawerRow.RecentEmpty -> AndleCard(containerColor = scheme.surfaceContainerLow) {
                        Text(
                            text = if (row.hasUsageAccess) "No recent apps yet" else "Usage access is off",
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurface,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (row.hasUsageAccess) {
                                "Apps you open will show up here."
                            } else {
                                "Andle can show recently used and suggested apps after you allow usage access in Android settings. Nothing is uploaded or stored."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                        if (!row.hasUsageAccess) {
                            Spacer(Modifier.height(10.dp))
                            AndlePillButton(
                                text = "Allow usage access",
                                onClick = viewModel::openUsageAccessSettings,
                                filled = false,
                            )
                        }
                    }
                    is DrawerRow.CategoryRow -> Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        row.groups.forEach { group ->
                            CategoryCard(
                                group = group,
                                iconPackKey = iconPack,
                                appRepository = viewModel.appRepository,
                                modifier = Modifier.weight(1f),
                                onClick = { viewModel.selectCategory(group.category) },
                            )
                        }
                        if (row.groups.size == 1) Spacer(Modifier.weight(1f))
                    }
                    is DrawerRow.LetterHeader -> Text(
                        text = row.letter.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.primary,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    DrawerRow.Loading -> Text(
                        text = "Loading installed apps…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 24.dp),
                    )
                }
            }
        }

        if (letterMap.isNotEmpty()) {
            AlphabetRail(
                letters = letterMap.keys.toList(),
                onSelect = { letter ->
                    val target = letterMap[letter] ?: return@AlphabetRail
                    scope.launch { listState.animateScrollToItem(target) }
                },
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 2.dp),
            )
        }
    }
}

/** Right-edge A–Z index that jumps the list to a letter. */
@Composable
private fun AlphabetRail(
    letters: List<Char>,
    onSelect: (Char) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .heightIn(max = 420.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceContainerHigh.copy(alpha = 0.9f))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 3.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        letters.forEach { letter ->
            Box(
                modifier = Modifier
                    .size(width = 22.dp, height = 19.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClickLabel = "Jump to $letter") { onSelect(letter) }
                    .semantics { contentDescription = "Jump to $letter" },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = letter.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = scheme.primary,
                )
            }
        }
    }
}

@Composable
private fun DrawerCategoryDetail(
    state: AppDrawerUiState,
    viewModel: AppDrawerViewModel,
    onLaunch: (InstalledApp) -> Unit,
    onLongPress: (InstalledApp) -> Unit,
) {
    val category = state.selectedCategory ?: return
    val scheme = MaterialTheme.colorScheme
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = category.displayName,
                    style = MaterialTheme.typography.headlineSmall,
                    color = scheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${state.categoryApps.size} apps",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        if (state.categoryApps.isEmpty()) {
            item {
                Text(
                    text = "No apps in this category yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        items(state.categoryApps.chunked(4)) { rowApps ->
            AppGridRow(
                apps = rowApps,
                appRepository = viewModel.appRepository,
                iconPackKey = state.prefs.iconPackPackage,
                onAppClick = onLaunch,
                onAppLongClick = onLongPress,
            )
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun DrawerSearchResults(
    results: List<InstalledApp>,
    viewModel: AppDrawerViewModel,
    iconPackKey: String,
    onLaunch: (InstalledApp) -> Unit,
    onLongPress: (InstalledApp) -> Unit,
) {
    if (results.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "No apps found",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Try a different app name or package.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(results.chunked(4)) { rowApps ->
            AppGridRow(rowApps, viewModel.appRepository, iconPackKey, onLaunch, onLongPress)
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun AppGridRow(
    apps: List<InstalledApp>,
    appRepository: AppRepository,
    iconPackKey: String,
    onAppClick: (InstalledApp) -> Unit,
    onAppLongClick: (InstalledApp) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        apps.forEach { app ->
            com.andle.feature.categories.AppIcon(
                app = app,
                appRepository = appRepository,
                modifier = Modifier.weight(1f),
                size = 56.dp,
                showLabel = true,
                iconPackKey = iconPackKey,
                onClick = { onAppClick(app) },
                onLongClick = { onAppLongClick(app) },
            )
        }
        repeat(4 - apps.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun CategoryCard(
    group: DrawerCategoryGroup,
    iconPackKey: String,
    appRepository: AppRepository,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = AndleTheme.colors
    val tint = colors.cardTints[group.category.ordinal % colors.cardTints.size]
    AndleCard(
        onClick = onClick,
        modifier = modifier,
        containerColor = tint,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = group.category.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${group.apps.size} apps",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                group.apps.take(2).forEach { app ->
                    com.andle.feature.categories.AppIcon(
                        app = app,
                        appRepository = appRepository,
                        size = 30.dp,
                        showLabel = false,
                        iconPackKey = iconPackKey,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DrawerAppActionSheet(
    app: InstalledApp,
    currentCategory: AppCategory,
    hasCorrection: Boolean,
    viewModel: AppDrawerViewModel,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = scheme.surface) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                com.andle.feature.categories.AppIcon(
                    app = app,
                    appRepository = viewModel.appRepository,
                    size = 48.dp,
                    showLabel = false,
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
            Spacer(Modifier.height(4.dp))
            Text(text = "Category", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            Text(
                text = "Corrections stay on this device and override automatic grouping.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AppCategory.entries.chunked(2).forEach { rowCategories ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rowCategories.forEach { category ->
                            AndleFilterChip(
                                text = category.displayName,
                                selected = category == currentCategory,
                                onClick = {
                                    viewModel.setCorrection(app, category)
                                    onDismiss()
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
            if (hasCorrection) {
                Text(
                    text = "Reset to automatic",
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable {
                            viewModel.clearCorrection(app)
                            onDismiss()
                        }
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                )
            }
            AndleDivider()
            SheetActionRow(icon = Icons.Rounded.Add, label = "Add to Home", tint = scheme.primary) {
                viewModel.addToHome(app)
                onDismiss()
            }
            SheetActionRow(icon = AndleIcons.EyeOff, label = "Hide app", tint = scheme.primary) {
                viewModel.hideApp(app)
                onDismiss()
            }
            SheetActionRow(icon = Icons.Rounded.Info, label = "App info", tint = scheme.primary) {
                viewModel.openAppInfo(app)
                onDismiss()
            }
            if (!app.isSystem) {
                SheetActionRow(icon = Icons.Rounded.Delete, label = "Uninstall", tint = scheme.error) {
                    viewModel.uninstall(app)
                    onDismiss()
                }
            }
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(text = label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
