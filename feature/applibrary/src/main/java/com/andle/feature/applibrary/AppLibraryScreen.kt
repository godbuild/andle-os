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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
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
import com.andle.core.designsystem.components.AndleInfoNote
import com.andle.core.designsystem.components.AndlePillButton
import com.andle.core.designsystem.components.AndleSectionHeader
import com.andle.core.designsystem.theme.AndleTheme
import com.andle.platform.apps.AppRepository
import kotlinx.coroutines.delay

@Composable
fun AppLibraryScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AppLibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.messages.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var actionApp by remember { mutableStateOf<InstalledApp?>(null) }
    val scheme = MaterialTheme.colorScheme

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshUsage()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(message) {
        if (message != null) {
            delay(2400)
            viewModel.consumeMessage()
        }
    }

    Surface(modifier = modifier.fillMaxSize(), color = scheme.background) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AndleCircleIconButton(
                    icon = Icons.Rounded.ArrowBack,
                    contentDescription = if (state.selectedCategory != null) "Back to categories" else "Close app library",
                    onClick = {
                        if (state.selectedCategory != null) viewModel.selectCategory(null) else onBack()
                    },
                    containerColor = scheme.surfaceContainerHigh,
                    iconTint = scheme.onSurface,
                )
                Spacer(Modifier.width(10.dp))
                LibrarySearchField(
                    query = state.query,
                    onQueryChange = viewModel::setQuery,
                    modifier = Modifier.weight(1f),
                )
            }
            message?.let { text ->
                AndleInfoNote(text = text, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
            when {
                state.query.isNotBlank() -> SearchResultsList(
                    results = state.searchResults,
                    viewModel = viewModel,
                    iconPackKey = state.prefs.iconPackPackage,
                    onLongPress = { actionApp = it },
                )
                state.selectedCategory != null -> CategoryDetailList(
                    state = state,
                    viewModel = viewModel,
                    onLongPress = { actionApp = it },
                )
                else -> LibraryHomeList(
                    state = state,
                    viewModel = viewModel,
                    onLongPress = { actionApp = it },
                )
            }
        }
    }

    actionApp?.let { app ->
        AppActionSheet(
            app = app,
            currentCategory = state.corrections[app.packageName] ?: app.category,
            hasCorrection = state.corrections.containsKey(app.packageName),
            viewModel = viewModel,
            onDismiss = { actionApp = null },
        )
    }
}

@Composable
private fun LibrarySearchField(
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
private fun LibraryHomeList(
    state: AppLibraryUiState,
    viewModel: AppLibraryViewModel,
    onLongPress: (InstalledApp) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val iconPack = state.prefs.iconPackPackage
    val gridModifier = Modifier.fillMaxSize()

    LazyColumn(
        modifier = gridModifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (state.prefs.showSuggestionsInLibrary && state.suggestions.isNotEmpty()) {
            item { AndleSectionHeader(title = "Suggestions", subtitle = "Local picks based on your usage and the time of day") }
            item {
                AppGridRow(state.suggestions.take(4), viewModel.appRepository, iconPack, viewModel::launch, onLongPress)
            }
        }
        if (state.prefs.showRecentsRowInLibrary) {
            item { AndleSectionHeader(title = "Recently used") }
            if (state.recentApps.isNotEmpty()) {
                item {
                    AppGridRow(state.recentApps.take(4), viewModel.appRepository, iconPack, viewModel::launch, onLongPress)
                }
            } else {
                item {
                    AndleCard(containerColor = scheme.surfaceContainerLow) {
                        Text(
                            text = if (state.hasUsageAccess) "No recent apps yet" else "Usage access is off",
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurface,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (state.hasUsageAccess) {
                                "Apps you open will show up here."
                            } else {
                                "Andle can show recently used and suggested apps after you allow usage access in Android settings. Nothing is uploaded or stored."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                        if (!state.hasUsageAccess) {
                            Spacer(Modifier.height(10.dp))
                            AndlePillButton(
                                text = "Allow usage access",
                                onClick = viewModel::openUsageAccessSettings,
                                filled = false,
                            )
                        }
                    }
                }
            }
        }
        if (state.groups.isNotEmpty()) {
            item {
                AndleSectionHeader(
                    title = "Categories",
                    subtitle = "Grouped on this device. Long-press any app to correct its category.",
                )
            }
            items(state.groups.chunked(2)) { rowGroups ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowGroups.forEach { group ->
                        CategoryCard(
                            group = group,
                            iconPackKey = iconPack,
                            appRepository = viewModel.appRepository,
                            modifier = Modifier.weight(1f),
                            onClick = { viewModel.selectCategory(group.category) },
                        )
                    }
                    if (rowGroups.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        if (state.alphabetical.isNotEmpty()) {
            item { AndleSectionHeader(title = "All apps", subtitle = "${state.alphabetical.sumOf { it.apps.size }} apps installed") }
            state.alphabetical.forEach { section ->
                item(key = "letter-${section.letter}") {
                    Text(
                        text = section.letter.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.primary,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                items(section.apps.chunked(4)) { rowApps ->
                    AppGridRow(rowApps, viewModel.appRepository, iconPack, viewModel::launch, onLongPress)
                }
            }
        }
        if (!state.loaded) {
            item {
                Text(
                    text = "Loading installed apps…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 24.dp),
                )
            }
        }
        item { Spacer(Modifier.height(28.dp)) }
    }
}

@Composable
private fun CategoryDetailList(
    state: AppLibraryUiState,
    viewModel: AppLibraryViewModel,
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
                onAppClick = viewModel::launch,
                onAppLongClick = onLongPress,
            )
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun SearchResultsList(
    results: List<InstalledApp>,
    viewModel: AppLibraryViewModel,
    iconPackKey: String,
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
            AppGridRow(rowApps, viewModel.appRepository, iconPackKey, viewModel::launch, onLongPress)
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
            AppIcon(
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
    group: CategoryGroup,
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
                    AppIcon(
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
private fun AppActionSheet(
    app: InstalledApp,
    currentCategory: AppCategory,
    hasCorrection: Boolean,
    viewModel: AppLibraryViewModel,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = scheme.surface) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(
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
    tint: androidx.compose.ui.graphics.Color,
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
