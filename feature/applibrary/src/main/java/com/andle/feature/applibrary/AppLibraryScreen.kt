package com.andle.feature.applibrary

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andle.core.common.model.AppCategory
import com.andle.core.common.model.InstalledApp
import com.andle.core.designsystem.components.AndleFilterChip
import com.andle.core.designsystem.components.AndleInfoNote
import kotlinx.coroutines.delay

/**
 * Andle's iPhone-inspired App Library.
 *
 * Categories are organised as expandable stacks you swipe between horizontally; the search bar
 * sits at the top and returns alphabetical results. The same composable is used as a page of the
 * Home pager (after the app pages) and as a standalone destination.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppLibraryScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    embedded: Boolean = false,
    viewModel: AppLibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.messages.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var actionApp by remember { mutableStateOf<InstalledApp?>(null) }
    val scheme = MaterialTheme.colorScheme
    val appRepository = viewModel.appRepository
    val categories = state.groups
    val pagerState = rememberPagerState(pageCount = { categories.size })

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshUsage()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(message) {
        if (message != null) {
            delay(2600)
            viewModel.consumeMessage()
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = if (embedded) Color.Transparent else scheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (embedded) Modifier else Modifier.statusBarsPadding())
                .imePadding(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!embedded) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(scheme.surfaceContainerHigh)
                            .clickable { onBack() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Close app library", tint = scheme.onSurface)
                    }
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "App Library",
                        style = MaterialTheme.typography.headlineSmall,
                        color = if (embedded) Color.White else scheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${state.alphabetical.sumOf { it.apps.size }} apps · ${categories.size} categories",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (embedded) Color.White.copy(alpha = 0.82f) else scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            LibrarySearchField(
                query = state.query,
                placeholder = "Search apps",
                onQueryChange = viewModel::setQuery,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )

            message?.let { text ->
                AndleInfoNote(text = text, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (state.query.isNotBlank()) {
                    SearchResults(state, appRepository, onLaunch = viewModel::launch, onOptions = { actionApp = it })
                } else {
                    Column(Modifier.fillMaxSize()) {
                        if (state.prefs.showRecentsRowInLibrary && state.recentApps.isNotEmpty()) {
                            Text(
                                text = "Recently used",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (embedded) Color.White else scheme.onBackground,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(state.recentApps.take(8), key = { "recent-${it.appKey}" }) { app ->
                                    AppIcon(
                                        app = app,
                                        appRepository = appRepository,
                                        size = 48.dp,
                                        showLabel = false,
                                        iconPackKey = state.prefs.iconPackPackage,
                                        onClick = { viewModel.launch(app) },
                                        onLongClick = { actionApp = app },
                                    )
                                }
                            }
                        }
                        if (categories.isEmpty()) {
                            Text(
                                text = "No applications found yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = strategyTextColor(embedded),
                                modifier = Modifier.padding(20.dp),
                            )
                        } else {
                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                pageSpacing = 16.dp,
                            ) { page ->
                                val group = categories.getOrNull(page) ?: return@HorizontalPager
                                CategoryStackPage(
                                    group = group,
                                    apps = group.apps,
                                    appRepository = appRepository,
                                    iconPackKey = state.prefs.iconPackPackage,
                                    embedded = embedded,
                                    onLaunch = viewModel::launch,
                                    onOptions = { actionApp = it },
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                repeat(categories.size) { index ->
                                    val selected = index == pagerState.currentPage
                                    Box(
                                        modifier = Modifier
                                            .padding(horizontal = 3.dp)
                                            .size(if (selected) 7.dp else 5.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (selected) {
                                                    if (embedded) Color.White else scheme.primary
                                                } else {
                                                    if (embedded) Color.White.copy(alpha = 0.45f) else scheme.outlineVariant
                                                },
                                            ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    actionApp?.let { app ->
        AppActionSheet(
            app = app,
            currentCategory = app.category,
            hasCorrection = app.packageName in state.corrections,
            onOpen = {
                viewModel.launch(app)
                actionApp = null
            },
            onAddToHome = {
                viewModel.addToHome(app)
                actionApp = null
            },
            onAppInfo = {
                viewModel.openAppInfo(app)
                actionApp = null
            },
            onUninstall = {
                viewModel.uninstall(app)
                actionApp = null
            },
            onCategory = { category ->
                viewModel.setCorrection(app, category)
                actionApp = null
            },
            onResetCategory = {
                viewModel.clearCorrection(app)
                actionApp = null
            },
            onDismiss = { actionApp = null },
        )
    }
}

@Composable
private fun strategyTextColor(embedded: Boolean): Color =
    if (embedded) Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant

@Composable
private fun LibrarySearchField(
    query: String,
    placeholder: String,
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
        modifier = modifier.fillMaxWidth(),
    ) { inner ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(scheme.surfaceContainerHigh)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(text = placeholder, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
                }
                inner()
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

/** Alphabetical search results, grouped under letter headers. */
@Composable
private fun SearchResults(
    state: AppLibraryUiState,
    appRepository: com.andle.platform.apps.AppRepository,
    onLaunch: (InstalledApp) -> Unit,
    onOptions: (InstalledApp) -> Unit,
) {
    val query = state.query.trim()
    val matches = state.alphabetical
        .flatMap { it.apps }
        .filter { app ->
            app.label.contains(query, ignoreCase = true) ||
                (state.prefs.searchMatchesPackages && app.packageName.contains(query, ignoreCase = true))
        }
        .sortedBy { it.label.lowercase() }
    val scheme = MaterialTheme.colorScheme
    if (matches.isEmpty()) {
        Text(
            text = "No apps match \"$query\"",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp),
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        var lastLetter: Char? = null
        matches.forEach { app ->
            val letter = app.label.firstOrNull { it.isLetter() }?.uppercaseChar() ?: '#'
            if (letter != lastLetter) {
                lastLetter = letter
                item(key = "header-$letter") {
                    Text(
                        text = letter.toString(),
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.primary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                }
            }
            item(key = "result-${app.appKey}") {
                AppRow(
                    app = app,
                    appRepository = appRepository,
                    iconPackKey = state.prefs.iconPackPackage,
                    onClick = { onLaunch(app) },
                    onOptions = { onOptions(app) },
                )
            }
        }
    }
}

@Composable
private fun AppRow(
    app: InstalledApp,
    appRepository: com.andle.platform.apps.AppRepository,
    iconPackKey: String,
    onClick: () -> Unit,
    onOptions: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(
            app = app,
            appRepository = appRepository,
            size = 44.dp,
            showLabel = false,
            iconPackKey = iconPackKey,
            onClick = onClick,
            onLongClick = onOptions,
            modifier = Modifier.weight(0f),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).clickable { onClick() }.padding(vertical = 8.dp)) {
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
        IconButton(onClick = onOptions) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "Options for ${app.label}", tint = scheme.onSurfaceVariant)
        }
    }
}

/**
 * One category of the library presented as an expandable stack: a preview of the first four
 * apps that expands in place to show every app in that category.
 */
@Composable
private fun CategoryStackPage(
    group: CategoryGroup,
    apps: List<InstalledApp>,
    appRepository: com.andle.platform.apps.AppRepository,
    iconPackKey: String,
    embedded: Boolean,
    onLaunch: (InstalledApp) -> Unit,
    onOptions: (InstalledApp) -> Unit,
) {
    var expanded by remember(group.category) { mutableStateOf(apps.size <= 4) }
    val scheme = MaterialTheme.colorScheme
    val titleColor = if (embedded) Color.White else scheme.onBackground
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = group.category.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    color = titleColor,
                )
                Text(
                    text = "${apps.size} ${if (apps.size == 1) "app" else "apps"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = titleColor.copy(alpha = 0.75f),
                )
            }
            if (apps.size > 4) {
                AndleFilterChip(
                    text = if (expanded) "Collapse" else "Expand",
                    selected = expanded,
                    onClick = { expanded = !expanded },
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        if (!expanded && apps.size > 4) {
            // Collapsed stack: 2x2 preview with the remaining count.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(scheme.surfaceContainerHigh)
                    .clickable { expanded = true }
                    .padding(14.dp),
            ) {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        apps.take(4).forEach { app ->
                            AppIcon(
                                app = app,
                                appRepository = appRepository,
                                size = 46.dp,
                                showLabel = false,
                                iconPackKey = iconPackKey,
                                onClick = { onLaunch(app) },
                                onLongClick = { onOptions(app) },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Tap to expand · ${apps.size} apps",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            apps.chunked(4).forEach { rowApps ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    rowApps.forEach { app ->
                        AppIcon(
                            app = app,
                            appRepository = appRepository,
                            size = 54.dp,
                            showLabel = true,
                            labelColor = if (embedded) Color.White else scheme.onSurface,
                            iconPackKey = iconPackKey,
                            onClick = { onLaunch(app) },
                            onLongClick = { onOptions(app) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(4 - rowApps.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppActionSheet(
    app: InstalledApp,
    currentCategory: AppCategory,
    hasCorrection: Boolean,
    onOpen: () -> Unit,
    onAddToHome: () -> Unit,
    onAppInfo: () -> Unit,
    onUninstall: () -> Unit,
    onCategory: (AppCategory) -> Unit,
    onResetCategory: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = scheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
        ) {
            Text(text = app.label, style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface)
            Text(
                text = app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            SheetAction("Open", onOpen)
            SheetAction("Add to Home", onAddToHome)
            SheetAction("App info", onAppInfo)
            if (!app.isSystem) SheetAction("Uninstall", onUninstall, destructive = true)
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Show in category",
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
            )
            AppCategory.entries.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { category ->
                        AndleFilterChip(
                            text = category.displayName,
                            selected = currentCategory == category,
                            onClick = { onCategory(category) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            if (hasCorrection) {
                Spacer(Modifier.height(10.dp))
                SheetAction("Use automatic category", onResetCategory)
            }
        }
    }
}

@Composable
private fun SheetAction(label: String, onClick: () -> Unit, destructive: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Text(
        text = label,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Medium,
        color = if (destructive) scheme.error else scheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(vertical = 12.dp, horizontal = 4.dp),
    )
}
