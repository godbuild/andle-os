package com.andle.feature.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import com.andle.core.designsystem.components.AndleIcons
import com.andle.core.designsystem.components.AndleInfoNote
import com.andle.core.designsystem.theme.AndleTheme
import kotlinx.coroutines.delay

/**
 * Andle's Categories page: the destination that follows the last application page.
 *
 * It lists every category that has apps on this device; opening one shows all of its apps.
 * Search finds any visible app by name (and package name when enabled). Apps the user hid are
 * removed from every list here. The same composable is used as a page of the Home pager and as a
 * standalone destination.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    embedded: Boolean = false,
    viewModel: CategoriesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.messages.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var actionApp by remember { mutableStateOf<InstalledApp?>(null) }
    val scheme = MaterialTheme.colorScheme
    val colors = AndleTheme.colors
    val appRepository = viewModel.appRepository
    val titleColor = if (embedded) colors.onWallpaper else scheme.onBackground
    val subtitleColor = if (embedded) colors.onWallpaper.copy(alpha = 0.78f) else scheme.onSurfaceVariant
    val openCategory = state.selectedCategory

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
                val showBackToCategories = openCategory != null
                if (!embedded || showBackToCategories) {
                    val onBackClick: () -> Unit = {
                        if (showBackToCategories) viewModel.closeCategory() else onBack()
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (embedded) colors.glassStrong else scheme.surfaceContainerHigh)
                            .clickable(onClickLabel = if (showBackToCategories) "Back to categories" else "Close categories") {
                                onBackClick()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowBack,
                            contentDescription = if (showBackToCategories) "Back to categories" else "Close categories",
                            tint = if (embedded) colors.onGlass else scheme.onSurface,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = openCategory?.displayName ?: "Categories",
                        style = MaterialTheme.typography.headlineSmall,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when {
                            openCategory != null -> {
                                val count = state.categoryApps.size
                                "$count ${if (count == 1) "app" else "apps"} in ${openCategory.displayName}"
                            }
                            else -> buildString {
                                append("${state.visibleAppCount} apps · ${state.groups.size} categories")
                                if (state.hiddenCount > 0) append(" · ${state.hiddenCount} hidden")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            CategoriesSearchField(
                query = state.query,
                placeholder = if (openCategory != null) "Search all apps" else "Search apps",
                onQueryChange = viewModel::setQuery,
                embedded = embedded,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )

            message?.let { text ->
                AndleInfoNote(text = text, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    state.query.isNotBlank() -> SearchResults(
                        state = state,
                        appRepository = appRepository,
                        embedded = embedded,
                        onLaunch = viewModel::launch,
                        onOptions = { actionApp = it },
                    )
                    openCategory != null -> CategoryDetail(
                        category = openCategory,
                        apps = state.categoryApps,
                        appRepository = appRepository,
                        embedded = embedded,
                        iconPackKey = state.prefs.iconPackPackage,
                        showLabels = state.prefs.showIconLabels,
                        onLaunch = viewModel::launch,
                        onOptions = { actionApp = it },
                    )
                    else -> CategoriesOverview(
                        state = state,
                        appRepository = appRepository,
                        embedded = embedded,
                        onOpenCategory = viewModel::selectCategory,
                        onLaunch = viewModel::launch,
                        onOptions = { actionApp = it },
                    )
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
            onHide = {
                viewModel.hideApp(app)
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
private fun CategoriesSearchField(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    embedded: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = AndleTheme.colors
    val fieldBackground = if (embedded) colors.searchFill else scheme.surfaceContainerHigh
    val textColor = if (embedded) colors.onGlass else scheme.onSurface
    val hintColor = if (embedded) colors.onGlassMuted else scheme.onSurfaceVariant
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = textColor),
        cursorBrush = SolidColor(scheme.primary),
        modifier = modifier.fillMaxWidth(),
    ) { inner ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(fieldBackground)
                .border(1.dp, colors.glassBorder, RoundedCornerShape(24.dp))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = hintColor, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(text = placeholder, style = MaterialTheme.typography.bodyLarge, color = hintColor)
                }
                inner()
            }
            if (query.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear search",
                    tint = hintColor,
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .clickable { onQueryChange("") },
                )
            }
        }
    }
}

/** Category cards: every category that holds apps, plus recents when usage access allows it. */
@Composable
private fun CategoriesOverview(
    state: CategoriesUiState,
    appRepository: com.andle.platform.apps.AppRepository,
    embedded: Boolean,
    onOpenCategory: (AppCategory) -> Unit,
    onLaunch: (InstalledApp) -> Unit,
    onOptions: (InstalledApp) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = AndleTheme.colors
    val labelColor = if (embedded) colors.onWallpaper else scheme.onBackground
    if (!state.loaded) {
        Text(
            text = "Loading your apps…",
            style = MaterialTheme.typography.bodyMedium,
            color = labelColor.copy(alpha = 0.85f),
            modifier = Modifier.padding(20.dp),
        )
        return
    }
    if (state.groups.isEmpty()) {
        Text(
            text = if (state.hiddenCount > 0) {
                "Every app is hidden. Restore apps in Settings → Categories."
            } else {
                "No applications found yet."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = labelColor.copy(alpha = 0.85f),
            modifier = Modifier.padding(20.dp),
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 12.dp),
    ) {
        if (state.prefs.showRecentsRowInLibrary && state.recentApps.isNotEmpty()) {
            item(key = "recents-title") {
                Text(
                    text = "Recently used",
                    style = MaterialTheme.typography.titleSmall,
                    color = labelColor,
                    modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                )
            }
            item(key = "recents-row") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(end = 8.dp),
                ) {
                    items(state.recentApps.take(8), key = { "recent-${it.appKey}" }) { app ->
                        AppIcon(
                            app = app,
                            appRepository = appRepository,
                            size = 46.dp,
                            showLabel = false,
                            iconPackKey = state.prefs.iconPackPackage,
                            onClick = { onLaunch(app) },
                            onLongClick = { onOptions(app) },
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
        item(key = "categories-title") {
            Text(
                text = "Categories",
                style = MaterialTheme.typography.titleSmall,
                color = labelColor,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        items(state.groups.chunked(2), key = { row -> "cat-" + row.joinToString { it.category.key } }) { row ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                row.forEach { group ->
                    CategoryCard(
                        group = group,
                        appRepository = appRepository,
                        iconPackKey = state.prefs.iconPackPackage,
                        embedded = embedded,
                        onClick = { onOpenCategory(group.category) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (state.hiddenCount > 0) {
            item(key = "hidden-note") {
                Text(
                    text = "${state.hiddenCount} ${if (state.hiddenCount == 1) "app is" else "apps are"} hidden. " +
                        "Restore them in Settings → Categories.",
                    style = MaterialTheme.typography.bodySmall,
                    color = labelColor.copy(alpha = 0.72f),
                    modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun CategoryCard(
    group: CategoryGroup,
    appRepository: com.andle.platform.apps.AppRepository,
    iconPackKey: String,
    embedded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = AndleTheme.colors
    val shape = RoundedCornerShape(24.dp)
    val titleColor = if (embedded) colors.onGlass else scheme.onSurface
    val subColor = if (embedded) colors.onGlassMuted else scheme.onSurfaceVariant
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (embedded) colors.glass else scheme.surfaceContainerLow, shape)
            .border(1.dp, colors.glassBorder, shape)
            .clickable(onClickLabel = "Open ${group.category.displayName}") { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = group.category.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${group.apps.size} ${if (group.apps.size == 1) "app" else "apps"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = subColor,
                )
            }
            Icon(
                imageVector = AndleIcons.Folder,
                contentDescription = null,
                tint = if (embedded) colors.onGlassMuted else scheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            group.apps.take(4).forEach { app ->
                AppIcon(
                    app = app,
                    appRepository = appRepository,
                    size = 36.dp,
                    showLabel = false,
                    iconPackKey = iconPackKey,
                    onClick = onClick,
                )
            }
        }
    }
}

@Composable
private fun CategoryDetail(
    category: AppCategory,
    apps: List<InstalledApp>,
    appRepository: com.andle.platform.apps.AppRepository,
    embedded: Boolean,
    iconPackKey: String,
    showLabels: Boolean,
    onLaunch: (InstalledApp) -> Unit,
    onOptions: (InstalledApp) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = AndleTheme.colors
    val labelColor = if (embedded) colors.onWallpaper else scheme.onSurface
    if (apps.isEmpty()) {
        Text(
            text = "No apps in ${category.displayName} right now. Apps move here automatically when they are installed.",
            style = MaterialTheme.typography.bodyMedium,
            color = labelColor.copy(alpha = 0.85f),
            modifier = Modifier.padding(20.dp),
        )
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        apps.chunked(4).forEach { rowApps ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                rowApps.forEach { app ->
                    AppIcon(
                        app = app,
                        appRepository = appRepository,
                        size = 54.dp,
                        showLabel = showLabels,
                        labelColor = labelColor,
                        shadowedLabel = embedded,
                        iconPackKey = iconPackKey,
                        onClick = { onLaunch(app) },
                        onLongClick = { onOptions(app) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(4 - rowApps.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Text(
            text = "Long-press an app to hide it, correct its category or open its Android details.",
            style = MaterialTheme.typography.bodySmall,
            color = labelColor.copy(alpha = 0.72f),
            modifier = Modifier.padding(bottom = 12.dp),
        )
    }
}

/** Search results: every visible app that matches, grouped under letter headers. */
@Composable
private fun SearchResults(
    state: CategoriesUiState,
    appRepository: com.andle.platform.apps.AppRepository,
    embedded: Boolean,
    onLaunch: (InstalledApp) -> Unit,
    onOptions: (InstalledApp) -> Unit,
) {
    val query = state.query.trim()
    val matches = state.searchResults
    val scheme = MaterialTheme.colorScheme
    val colors = AndleTheme.colors
    val labelColor = if (embedded) colors.onWallpaper else scheme.onSurface
    val mutedColor = if (embedded) colors.onWallpaper.copy(alpha = 0.78f) else scheme.onSurfaceVariant
    if (matches.isEmpty()) {
        Text(
            text = "No apps match \"$query\"",
            style = MaterialTheme.typography.bodyMedium,
            color = mutedColor,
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
                        color = if (embedded) labelColor else scheme.primary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                }
            }
            item(key = "result-${app.appKey}") {
                AppRow(
                    app = app,
                    appRepository = appRepository,
                    iconPackKey = state.prefs.iconPackPackage,
                    titleColor = labelColor,
                    subtitleColor = mutedColor,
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
    titleColor: Color,
    subtitleColor: Color,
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
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).clickable { onClick() }.padding(vertical = 8.dp)) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.titleMedium,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = app.category.displayName,
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor,
            )
        }
        IconButton(onClick = onOptions) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "Options for ${app.label}", tint = subtitleColor)
        }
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
    onHide: () -> Unit,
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
                .heightIn(max = 640.dp)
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
            SheetAction("Hide app", onHide)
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
