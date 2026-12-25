package com.andle.feature.settings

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.andle.core.designsystem.components.AndleCard
import com.andle.core.designsystem.components.AndleIcons
import com.andle.core.designsystem.components.AndleInfoNote
import com.andle.core.designsystem.components.AndleLogo
import com.andle.core.designsystem.components.AndlePillButton
import com.andle.core.designsystem.components.AndleSectionHeader
import com.andle.core.designsystem.components.AndleTopBar
import com.andle.core.designsystem.components.IconTile
import com.andle.core.designsystem.theme.AndleTheme
import kotlinx.coroutines.delay

enum class SettingsSection(val title: String, val subtitle: String, val icon: ImageVector) {
    APPEARANCE("Appearance & Themes", "Theme, accent, fonts, icon packs, transparency", AndleIcons.Palette),
    HOME("Home Screen & Icons", "Icon size, grid, spacing, labels, dock, pages", AndleIcons.Grid),
    WIDGETS("Widgets & Smart Stack", "Smart Stack cards, rotation, weather", AndleIcons.Widgets),
    SIDE_DOCK("Side Dock", "Floating handle, placement, shortcuts", AndleIcons.Sidebar),
    DYNAMIC_PORT("Dynamic Port", "Live activities pill: calls, media, charging, timers", AndleIcons.Island),
    STATUS_BAR("Status Bar", "Clock style, battery, notifications and Control Centre buttons", AndleIcons.StatusBar),
    NAVIGATION("Gestures & Navigation", "On-Home gestures; Android owns system navigation", AndleIcons.Navigation),
    NOTIFICATIONS("Notification Centre & Control Centre", "Grouping, history, access, controls", AndleIcons.Bell),
    APP_LIBRARY("App Library & Search", "Suggestions, recents, categories", AndleIcons.Library),
    PRIVACY("Privacy & Permissions", "Permission status, explanations, controls", AndleIcons.Shield),
    BACKUP("Backup & Restore", "Export and import your configuration", AndleIcons.Database),
    ABOUT("About Andle OS", "Version, build, help, feedback", Icons.Rounded.Info),
}

private data class SearchEntry(val label: String, val section: SettingsSection)

private val searchIndex: List<SearchEntry> = listOf(
    SearchEntry("Theme mode, light, dark, automatic", SettingsSection.APPEARANCE),
    SearchEntry("Accent color / palette", SettingsSection.APPEARANCE),
    SearchEntry("Wallpaper colors", SettingsSection.APPEARANCE),
    SearchEntry("Font style", SettingsSection.APPEARANCE),
    SearchEntry("Transparency", SettingsSection.APPEARANCE),
    SearchEntry("Reduce motion, animations", SettingsSection.APPEARANCE),
    SearchEntry("Icon pack", SettingsSection.APPEARANCE),
    SearchEntry("Saved themes", SettingsSection.APPEARANCE),
    SearchEntry("Icon size", SettingsSection.HOME),
    SearchEntry("Grid columns", SettingsSection.HOME),
    SearchEntry("Rows per page", SettingsSection.HOME),
    SearchEntry("Horizontal spacing, vertical spacing", SettingsSection.HOME),
    SearchEntry("Icon labels", SettingsSection.HOME),
    SearchEntry("Folder style", SettingsSection.HOME),
    SearchEntry("Dock shortcuts", SettingsSection.HOME),
    SearchEntry("Home pages", SettingsSection.HOME),
    SearchEntry("Smart Stack cards and rotation", SettingsSection.WIDGETS),
    SearchEntry("Weather city", SettingsSection.WIDGETS),
    SearchEntry("Suggestions row", SettingsSection.WIDGETS),
    SearchEntry("Side dock position, opacity, handle", SettingsSection.SIDE_DOCK),
    SearchEntry("Dynamic Port, live activities, calls, media, charging", SettingsSection.DYNAMIC_PORT),
    SearchEntry("Dynamic Port timer, stopwatch, hotspot, navigation", SettingsSection.DYNAMIC_PORT),
    SearchEntry("Battery percentage, low battery, power saving", SettingsSection.STATUS_BAR),
    SearchEntry("Clock style", SettingsSection.STATUS_BAR),
    SearchEntry("Show status bar", SettingsSection.STATUS_BAR),
    SearchEntry("Gestures, swipe up, swipe down", SettingsSection.NAVIGATION),
    SearchEntry("System navigation", SettingsSection.NAVIGATION),
    SearchEntry("Notification access", SettingsSection.NOTIFICATIONS),
    SearchEntry("Notification grouping and history", SettingsSection.NOTIFICATIONS),
    SearchEntry("Notification Centre, swipe to dismiss, clear all", SettingsSection.NOTIFICATIONS),
    SearchEntry("Control Centre, brightness, volume, Wi-Fi, Bluetooth", SettingsSection.NOTIFICATIONS),
    SearchEntry("Suggestions, recent apps", SettingsSection.APP_LIBRARY),
    SearchEntry("Search app package names", SettingsSection.APP_LIBRARY),
    SearchEntry("Usage access", SettingsSection.APP_LIBRARY),
    SearchEntry("Clear local usage data", SettingsSection.APP_LIBRARY),
    SearchEntry("Permissions dashboard", SettingsSection.PRIVACY),
    SearchEntry("Default launcher", SettingsSection.PRIVACY),
    SearchEntry("Overlay permission", SettingsSection.PRIVACY),
    SearchEntry("Export backup, import backup", SettingsSection.BACKUP),
    SearchEntry("Version, build number, help, feedback", SettingsSection.ABOUT),
)

@Composable
fun SettingsScreen(
    sectionName: String?,
    onBack: () -> Unit,
    onOpenSection: (SettingsSection) -> Unit,
    onOpenSetup: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshPermissions()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(message) {
        if (message != null) {
            delay(5000)
            viewModel.consumeMessage()
        }
    }

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val section = sectionName?.let { name -> SettingsSection.entries.firstOrNull { it.name == name } }
        if (section == null) {
            SettingsOverview(
                state = state,
                message = message,
                onBack = onBack,
                onOpenSection = onOpenSection,
                onOpenSetup = onOpenSetup,
            )
        } else {
            SettingsDetail(
                section = section,
                state = state,
                message = message,
                viewModel = viewModel,
                onBack = onBack,
                onOpenSetup = onOpenSetup,
            )
        }
    }
}

@Composable
private fun SettingsOverview(
    state: SettingsUiState,
    message: String?,
    onBack: () -> Unit,
    onOpenSection: (SettingsSection) -> Unit,
    onOpenSetup: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = AndleTheme.colors
    var query by rememberSaveable { mutableStateOf("") }
    val trimmed = query.trim()
    val results = if (trimmed.isEmpty()) {
        emptyList()
    } else {
        searchIndex.filter { it.label.contains(trimmed, ignoreCase = true) || it.section.title.contains(trimmed, ignoreCase = true) }
    }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        AndleTopBar(title = "Andle Settings", onBack = onBack)
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SettingsSearchField(query = query, onQueryChange = { query = it })
            }
            if (trimmed.isEmpty()) {
                item { SettingsHeroCard(state, onOpenSection) }
            }
            message?.let { text ->
                item { AndleInfoNote(text = text) }
            }
            if (trimmed.isNotEmpty()) {
                if (results.isEmpty()) {
                    item {
                        AndleCard(containerColor = scheme.surfaceContainerLow) {
                            Text(
                                text = "No settings match \"$trimmed\"",
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface,
                            )
                            Text(
                                text = "Try words like theme, icon size, dock, smart stack, battery, gesture or backup.",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                items(results, key = { it.label + it.section.name }) { result ->
                    AndleCard(
                        onClick = {
                            query = ""
                            onOpenSection(result.section)
                        },
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconTile(icon = result.section.icon, tint = scheme.primary, size = 38)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = result.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = scheme.onSurface,
                                )
                                Text(
                                    text = result.section.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            } else {
                item { AndleSectionHeader(title = "Settings", subtitle = "Everything you can tune in Andle OS") }
                items(SettingsSection.entries.chunked(2)) { rowSections ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rowSections.forEach { section ->
                            val tint = colors.cardTints[section.ordinal % colors.cardTints.size]
                            AndleCard(
                                onClick = { onOpenSection(section) },
                                modifier = Modifier.weight(1f),
                                containerColor = tint,
                                contentPadding = PaddingValues(14.dp),
                            ) {
                                IconTile(icon = section.icon, tint = scheme.primary, size = 38)
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = section.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = scheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = section.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (rowSections.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                item { SetupAssistantCard(onOpenSetup) }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun SettingsSearchField(query: String, onQueryChange: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
        cursorBrush = SolidColor(scheme.primary),
        modifier = Modifier.fillMaxWidth(),
    ) { inner ->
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
                        text = "Search settings",
                        style = MaterialTheme.typography.bodyLarge,
                        color = scheme.onSurfaceVariant,
                    )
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

@Composable
private fun SettingsHeroCard(state: SettingsUiState, onOpenSection: (SettingsSection) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val granted = listOf(
        state.permissions.isDefaultLauncher,
        state.permissions.hasNotificationAccess,
        state.permissions.hasOverlay,
        state.permissions.hasUsageAccess,
    ).count { it }
    AndleCard(
        onClick = { onOpenSection(SettingsSection.PRIVACY) },
        containerColor = scheme.primaryContainer,
        border = null,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AndleLogo(size = 56.dp, paletteId = state.prefs.accentId)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Andle OS",
                    style = MaterialTheme.typography.headlineSmall,
                    color = scheme.onPrimaryContainer,
                )
                Text(
                    text = "Version ${state.versionName} · build ${state.versionCode}",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "$granted of 4 optional permissions active · tap for the privacy dashboard",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onPrimaryContainer.copy(alpha = 0.85f),
                )
            }
        }
    }
}

@Composable
private fun SetupAssistantCard(onOpenSetup: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    AndleCard(onClick = onOpenSetup, containerColor = scheme.surfaceContainerLow) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon = AndleIcons.Navigation, tint = scheme.tertiary, size = 42)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Setup assistant",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                )
                Text(
                    text = "Revisit default launcher, permissions, navigation and appearance steps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        AndlePillButton(text = "Open setup assistant", onClick = onOpenSetup, filled = false)
    }
}

@Composable
private fun SettingsDetail(
    section: SettingsSection,
    state: SettingsUiState,
    message: String?,
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenSetup: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        AndleTopBar(title = section.title, onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            message?.let { text -> AndleInfoNote(text = text) }
            when (section) {
                SettingsSection.APPEARANCE -> AppearanceSection(state, viewModel)
                SettingsSection.HOME -> HomeSection(state, viewModel)
                SettingsSection.WIDGETS -> WidgetsSection(state, viewModel)
                SettingsSection.SIDE_DOCK -> com.andle.feature.sidedock.SideDockSettingsSection()
                SettingsSection.DYNAMIC_PORT -> DynamicPortSection(state, viewModel)
                SettingsSection.STATUS_BAR -> StatusBarSection(state, viewModel)
                SettingsSection.NAVIGATION -> NavigationSection(state, viewModel)
                SettingsSection.NOTIFICATIONS -> NotificationsSection(state, viewModel)
                SettingsSection.APP_LIBRARY -> AppLibrarySection(state, viewModel)
                SettingsSection.PRIVACY -> PrivacySection(state, viewModel)
                SettingsSection.BACKUP -> BackupSection(state, viewModel)
                SettingsSection.ABOUT -> AboutSection(state, viewModel, onOpenSetup)
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}
