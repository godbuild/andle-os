package com.andle.feature.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.core.content.ContextCompat
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.andle.core.common.model.FolderStyle
import com.andle.core.common.model.SmartStackStyle
import com.andle.core.common.model.ThemeMode
import com.andle.core.common.model.WidgetRotation
import com.andle.core.data.db.SavedThemeEntity
import com.andle.core.designsystem.components.AndleBadge
import com.andle.core.designsystem.components.AndleCard
import com.andle.core.designsystem.components.AndleChoiceField
import com.andle.core.designsystem.components.AndleDivider
import com.andle.core.designsystem.components.AndleFilterChip
import com.andle.core.designsystem.components.AndleIcons
import com.andle.core.designsystem.components.AndleInfoNote
import com.andle.core.designsystem.components.AndleLogo
import com.andle.core.designsystem.components.AndlePillButton
import com.andle.core.designsystem.components.AndleSectionHeader
import com.andle.core.designsystem.components.AndleSliderRow
import com.andle.core.designsystem.components.AndleSwitchRow
import com.andle.core.designsystem.components.AndleTextPromptDialog
import com.andle.core.designsystem.components.AndleValueRow
import com.andle.core.designsystem.components.IconTile
import com.andle.core.designsystem.theme.AndleFont
import com.andle.core.designsystem.theme.AndlePalettes
import com.andle.core.designsystem.theme.paletteById
import com.andle.platform.model.WeatherSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

// ---------------------------------------------------------------- Appearance

@Composable
internal fun AppearanceSection(state: SettingsUiState, viewModel: SettingsViewModel) {
    val prefs = state.prefs
    val scheme = MaterialTheme.colorScheme
    val themeMode = ThemeMode.fromKey(prefs.themeMode)
    var showSaveDialog by remember { mutableStateOf(false) }

    AndleCard {
        AndleSectionHeader(title = "Live preview", subtitle = "Palette, mode, font and glass opacity update instantly.")
        Spacer(Modifier.height(10.dp))
        ThemePreviewCard(
            paletteId = prefs.accentId,
            themeMode = themeMode,
            fontId = prefs.fontId,
            transparency = prefs.transparency,
        )
    }

    AndleCard {
        AndleChoiceField(
            title = "Theme mode",
            options = listOf("Automatic", "Light", "Dark"),
            selectedIndex = when (themeMode) {
                ThemeMode.SYSTEM -> 0
                ThemeMode.LIGHT -> 1
                ThemeMode.DARK -> 2
            },
            onSelect = { index ->
                viewModel.setThemeMode(
                    when (index) {
                        0 -> ThemeMode.SYSTEM
                        1 -> ThemeMode.LIGHT
                        else -> ThemeMode.DARK
                    },
                )
            },
            subtitle = "Automatic follows the system dark theme.",
        )
        AndleDivider()
        Text(text = "Accent & palette", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        Spacer(Modifier.height(8.dp))
        AndlePalettes.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { palette ->
                    PaletteSwatch(
                        paletteId = palette.id,
                        name = palette.name,
                        selected = prefs.accentId == palette.id,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.setAccent(palette.id) },
                    )
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (prefs.accentId.startsWith("custom:")) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(scheme.secondaryContainer)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val custom = paletteById(prefs.accentId)
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(custom.navy, custom.primary, custom.lightBlue))),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Using a palette extracted from your wallpaper",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSecondaryContainer,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        AndleSwitchRow(
            title = "Use wallpaper colors",
            subtitle = "Extracts a five-color palette from the current wallpaper on this device.",
            checked = prefs.wallpaperColors || prefs.accentId.startsWith("custom:"),
            onCheckedChange = viewModel::setWallpaperColors,
            icon = AndleIcons.Palette,
        )
    }

    AndleCard {
        AndleChoiceField(
            title = "Font style",
            options = AndleFont.entries.map { it.label },
            selectedIndex = AndleFont.entries.indexOfFirst { it.key == prefs.fontId }.coerceAtLeast(0),
            onSelect = { viewModel.setFont(AndleFont.entries[it].key) },
            subtitle = "Headings and numbers follow this family; body text stays at 14sp or larger.",
        )
        AndleSliderRow(
            title = "Glass transparency",
            subtitle = "How opaque cards, dock and widget surfaces are.",
            valueText = "${prefs.transparency}%",
            value = prefs.transparency.toFloat(),
            valueRange = 20f..100f,
            onValueChange = { viewModel.setTransparency(it.roundToInt()) },
        )
        AndleDivider()
        AndleSwitchRow(
            title = "Reduce motion",
            subtitle = "Removes slide, fade and scale transitions. Andle also follows Android's \"Remove animations\" setting automatically.",
            checked = prefs.reduceMotion,
            onCheckedChange = viewModel::setReduceMotion,
        )
    }

    AndleCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(text = "Saved themes", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Text(
                    text = "${state.themes.size} saved on this device",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            AndlePillButton(text = "Save current", onClick = { showSaveDialog = true }, icon = Icons.Rounded.Add)
        }
        if (state.themes.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Save the current palette, mode, font and transparency as a theme you can reapply anytime.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        state.themes.forEach { theme ->
            SavedThemeRow(
                theme = theme,
                onApply = { viewModel.applyTheme(theme) },
                onDelete = { viewModel.deleteTheme(theme) },
            )
        }
    }

    if (showSaveDialog) {
        AndleTextPromptDialog(
            title = "Save theme",
            initial = "My Andle theme",
            confirmLabel = "Save",
            onConfirm = { name -> viewModel.saveTheme(name) },
            onDismiss = { showSaveDialog = false },
        )
    }
}

@Composable
private fun PaletteSwatch(
    paletteId: String,
    name: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = paletteById(paletteId)
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(palette.navy, palette.primary, palette.lightBlue)))
                .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) scheme.primary else scheme.outlineVariant,
                    shape = CircleShape,
                ),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) scheme.primary else scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SavedThemeRow(
    theme: SavedThemeEntity,
    onApply: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val palette = paletteById(theme.paletteId)
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(palette.navy, palette.primary, palette.lightBlue))),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = theme.name,
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${palette.name} · ${theme.themeMode.lowercase().replaceFirstChar { it.uppercase() }} · ${theme.transparency}%",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AndlePillButton(text = "Apply", onClick = onApply, filled = false)
        IconButton(onClick = onDelete) {
            Icon(Icons.Rounded.Delete, contentDescription = "Delete ${theme.name}", tint = scheme.error)
        }
    }
}

// ---------------------------------------------------------------- Home & icons

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeSection(state: SettingsUiState, viewModel: SettingsViewModel) {
    val prefs = state.prefs
    val scheme = MaterialTheme.colorScheme
    var showDockPicker by remember { mutableStateOf(false) }

    AndleCard {
        AndleSectionHeader(title = "Home preview", subtitle = "Reflects icon size, grid, spacing and label settings.")
        Spacer(Modifier.height(10.dp))
        HomeGridPreviewCard(prefs)
    }

    AndleCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(text = "Home pages", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Text(
                    text = "${state.pageCount} ${if (state.pageCount == 1) "page" else "pages"} configured",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            AndlePillButton(text = "Add page", onClick = viewModel::addPage, icon = Icons.Rounded.Add)
        }
        Spacer(Modifier.height(8.dp))
        AndleInfoNote(
            text = "Long-press the Home screen to edit: drag icons, create folders, add or remove pages and widgets, and move apps between pages.",
        )
    }
}

// ---------------------------------------------------------------- Application icons

@Composable
internal fun IconsSection(state: SettingsUiState, viewModel: SettingsViewModel) {
    val prefs = state.prefs
    val scheme = MaterialTheme.colorScheme
    AndleCard {
        AndleSliderRow(
            title = "Icon size",
            subtitle = "Changes the real displayed icon dimensions.",
            valueText = "${prefs.iconSizeDp} dp",
            value = prefs.iconSizeDp.toFloat(),
            valueRange = 40f..76f,
            onValueChange = { viewModel.setIconSize(it.roundToInt()) },
        )
        AndleChoiceField(
            title = "Grid columns",
            options = listOf("3", "4", "5", "6"),
            selectedIndex = (prefs.gridColumns - 3).coerceIn(0, 3),
            onSelect = { viewModel.setGridColumns(it + 3) },
            subtitle = "Icons scale down automatically so nothing overlaps or clips.",
        )
        AndleChoiceField(
            title = "Rows per page",
            options = listOf("Auto", "3", "4", "5", "6"),
            selectedIndex = if (prefs.gridRows == 0) 0 else (prefs.gridRows - 2).coerceIn(1, 4),
            onSelect = { index -> if (index == 0) viewModel.setAutoRows() else viewModel.setGridRows(index + 2) },
            subtitle = "Auto fits as many rows as the screen can show without clipping.",
        )
        AndleSliderRow(
            title = "Horizontal spacing",
            valueText = "${prefs.horizontalSpacing} dp",
            value = prefs.horizontalSpacing.toFloat(),
            valueRange = 0f..24f,
            onValueChange = { viewModel.setHorizontalSpacing(it.roundToInt()) },
        )
        AndleSliderRow(
            title = "Vertical spacing",
            valueText = "${prefs.verticalSpacing} dp",
            value = prefs.verticalSpacing.toFloat(),
            valueRange = 0f..24f,
            onValueChange = { viewModel.setVerticalSpacing(it.roundToInt()) },
        )
        AndleDivider()
        AndleSwitchRow(
            title = "Show app labels",
            subtitle = "Names under icons on pages, folders and suggestions.",
            checked = prefs.showIconLabels,
            onCheckedChange = viewModel::setShowIconLabels,
        )
        AndleSwitchRow(
            title = "Show dock labels",
            checked = prefs.dockShowLabels,
            onCheckedChange = viewModel::setDockShowLabels,
        )
        AndleDivider()
        AndleChoiceField(
            title = "Folder appearance",
            options = listOf("Glass", "Solid", "Outlined"),
            selectedIndex = when (FolderStyle.fromKey(prefs.folderStyle)) {
                FolderStyle.GLASS -> 0
                FolderStyle.SOLID -> 1
                FolderStyle.OUTLINED -> 2
            },
            onSelect = { viewModel.setFolderStyle(listOf("GLASS", "SOLID", "OUTLINED")[it]) },
        )
    }

    AndleCard {
        Text(text = "Icon pack", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        Text(
            text = "Andle supports ADW-compatible icon packs installed on your device.",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        val options = listOf("" to "System default") + state.iconPacks.map { it.packageName to it.label }
        options.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (pkg, label) ->
                    AndleFilterChip(
                        text = label,
                        selected = prefs.iconPackPackage == pkg,
                        onClick = { viewModel.setIconPack(pkg) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (state.iconPacks.isEmpty()) {
            AndleInfoNote(text = "No icon packs found. Install an ADW-compatible icon pack, then refresh.")
            Spacer(Modifier.height(8.dp))
        }
        AndlePillButton(
            text = if (state.iconPacks.isEmpty()) "Refresh icon packs" else "Rescan icon packs",
            onClick = viewModel::refreshIconPacks,
            filled = false,
        )
    }
}

// ---------------------------------------------------------------- Bottom Dock

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BottomDockSection(state: SettingsUiState, viewModel: SettingsViewModel) {
    val prefs = state.prefs
    val scheme = MaterialTheme.colorScheme
    var showDockPicker by remember { mutableStateOf(false) }
    AndleCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(text = "Dock shortcuts", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Text(
                    text = "${state.dock.size} of 6 apps pinned",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            AndlePillButton(
                text = if (state.dock.size >= 6) "Full" else "Add app",
                onClick = { showDockPicker = true },
                enabled = state.dock.size < 6,
                icon = Icons.Rounded.Add,
            )
        }
        state.dock.forEachIndexed { index, shortcut ->
            val app = state.apps.firstOrNull { it.appKey == shortcut.appKey }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(scheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = (app?.label ?: "?").take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSecondaryContainer,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = app?.label ?: shortcut.appKey.substringBefore('/'),
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Slot ${index + 1}",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { viewModel.removeDockShortcut(shortcut.appKey) }) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Remove from dock", tint = scheme.error)
                }
            }
        }
        if (state.dock.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "The dock is empty. Add up to 6 favourites for one-tap access on every Home page.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
    if (showDockPicker) {
        ModalBottomSheet(onDismissRequest = { showDockPicker = false }, containerColor = scheme.surface) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                Text(text = "Add a dock shortcut", style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface)
                Text(
                    text = "Pick an app to pin to the dock.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                    items(
                        state.apps.filter { app -> state.dock.none { it.appKey == app.appKey } },
                        key = { it.appKey },
                    ) { app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    viewModel.addDockShortcut(app)
                                    showDockPicker = false
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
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
                            Icon(Icons.Rounded.Add, contentDescription = "Add ${app.label}", tint = scheme.primary)
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Widgets & Smart Stack

@Composable
internal fun WidgetsSection(state: SettingsUiState, viewModel: SettingsViewModel) {
    val prefs = state.prefs
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    var cityInput by remember(prefs.weatherCity) { mutableStateOf(prefs.weatherCity) }
    val provider = com.andle.core.common.weather.WeatherProvider.fromKey(prefs.weatherProvider)
    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        if (granted.values.any { it }) viewModel.useCurrentLocation() else viewModel.reportLocationDenied()
    }

    AndleInfoNote(
        text = "Add third-party or Andle widgets from the Home screen: long-press Home, then \"Add widget\". Widgets are hosted with Android's AppWidgetHost.",
    )

    AndleCard {
        AndleSwitchRow(
            title = "Weather widget",
            subtitle = "Shown beside the clock and inside the Smart Stack. Forecasts come from ${provider.label}.",
            checked = prefs.weatherEnabled,
            onCheckedChange = viewModel::setWeatherEnabled,
            icon = AndleIcons.Sun,
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = cityInput,
                onValueChange = { cityInput = it },
                singleLine = true,
                label = { Text("City") },
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            AndlePillButton(text = "Update", onClick = { viewModel.setWeatherCity(cityInput) })
        }
        Spacer(Modifier.height(8.dp))
        AndlePillButton(
            text = "Use my current location",
            onClick = {
                if (com.andle.platform.weather.LocationResolver.hasLocationPermission(context)) {
                    viewModel.useCurrentLocation()
                } else {
                    locationLauncher.launch(
                        arrayOf(
                            android.Manifest.permission.ACCESS_COARSE_LOCATION,
                            android.Manifest.permission.ACCESS_FINE_LOCATION,
                        ),
                    )
                }
            },
            filled = false,
        )
        Spacer(Modifier.height(10.dp))
        AndleChoiceField(
            title = "Weather provider",
            options = com.andle.core.common.weather.WeatherProvider.selectable.map { it.label },
            selectedIndex = com.andle.core.common.weather.WeatherProvider.selectable.indexOf(provider).coerceAtLeast(0),
            onSelect = { index ->
                viewModel.setWeatherProvider(com.andle.core.common.weather.WeatherProvider.selectable[index].key)
            },
            subtitle = provider.description,
        )
        Spacer(Modifier.height(8.dp))
        val snapshot: WeatherSnapshot? = state.weather
        Text(
            text = when {
                snapshot != null && snapshot.isValid ->
                    "${snapshot.city}: ${snapshot.temperatureC.roundToInt()}° · ${snapshot.description} · H ${snapshot.highC.roundToInt()}° L ${snapshot.lowC.roundToInt()}°"
                prefs.weatherCity.isBlank() -> "No city set yet. Enter a city name and tap Update."
                else -> "No cached forecast yet for ${prefs.weatherCity}."
            },
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        AndleInfoNote(
            text = "Weather refreshes every 30 minutes with WorkManager when a network is available and caches the last forecast for offline use. \"Use my current location\" asks Android for location access and uses the device's last known fix to find your city; you can always type a city instead. The provider you pick is used for every refresh.",
        )
    }

    AndleCard {
        AndleSwitchRow(
            title = "Suggestions row",
            subtitle = "Up to four suggested apps under the Smart Stack. Needs usage access and is computed on-device.",
            checked = prefs.showSuggestionsRow,
            onCheckedChange = viewModel::setShowSuggestionsRow,
        )
    }
}

// ---------------------------------------------------------------- Smart Stack

@Composable
internal fun SmartStackSection(state: SettingsUiState, viewModel: SettingsViewModel) {
    val prefs = state.prefs
    val scheme = MaterialTheme.colorScheme
    AndleCard {
        AndleSwitchRow(
            title = "Show Smart Stack",
            subtitle = "A glass card deck on the Home screen you can swipe through.",
            checked = prefs.showSmartStack,
            onCheckedChange = viewModel::setShowSmartStack,
            icon = AndleIcons.Widgets,
        )
        AndleDivider()
        AndleChoiceField(
            title = "Smart Stack rotation",
            options = listOf("Off", "5 min", "15 min", "30 min", "Hourly"),
            selectedIndex = WidgetRotation.selectable.indexOf(WidgetRotation.fromKey(prefs.smartStackRotation)).coerceAtLeast(0),
            onSelect = { viewModel.setSmartStackRotation(WidgetRotation.selectable[it].name) },
            subtitle = "Automatic rotation cycles the cards while the Home screen is visible.",
        )
        AndleChoiceField(
            title = "Stack appearance",
            options = listOf("Glass", "Solid"),
            selectedIndex = if (SmartStackStyle.fromKey(prefs.smartStackStyle) == SmartStackStyle.SOLID) 1 else 0,
            onSelect = { viewModel.setSmartStackStyle(if (it == 0) "GLASS" else "SOLID") },
        )
        AndleDivider()
        Text(text = "Cards in the stack", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        AndleSwitchRow(
            title = "Date & time",
            checked = prefs.smartStackShowClock,
            onCheckedChange = viewModel::setSmartStackClock,
        )
        AndleSwitchRow(
            title = "Weather",
            checked = prefs.smartStackShowWeather,
            onCheckedChange = viewModel::setSmartStackWeather,
        )
        AndleSwitchRow(
            title = "Calendar",
            checked = prefs.smartStackShowCalendar,
            onCheckedChange = viewModel::setSmartStackCalendar,
        )
        AndleSwitchRow(
            title = "Battery",
            checked = prefs.smartStackShowBattery,
            onCheckedChange = viewModel::setSmartStackBattery,
        )
        AndleDivider()
        Text(text = "Card order", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        Text(
            text = "Rearrange the cards in the Smart Stack with the arrows. Enabled cards follow this order when you swipe through the stack.",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        val stackWidgetIds = remember(prefs.smartStackWidgets) {
            com.andle.core.data.prefs.decodeWidgetIdList(prefs.smartStackWidgets)
        }
        val stackKeys = remember(prefs.smartStackOrder, stackWidgetIds) {
            val known = listOf("clock", "weather", "calendar", "battery")
            val widgets = stackWidgetIds.map { "widget:$it" }
            val valid = known + widgets
            val configured = prefs.smartStackOrder.split(',').map { it.trim() }.filter { it in valid }
            (configured + valid.filterNot { it in configured }).distinct()
        }
        stackKeys.forEachIndexed { index, key ->
            val widgetId = if (key.startsWith("widget:")) key.removePrefix("widget:").toIntOrNull() else null
            val label = when {
                key == "clock" -> "Date & time"
                key == "weather" -> "Weather"
                key == "calendar" -> "Calendar"
                key == "battery" -> "Battery"
                widgetId != null -> "App widget #$widgetId"
                else -> key
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${index + 1}. $label",
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (widgetId != null) {
                    IconButton(onClick = { viewModel.removeSmartStackWidget(widgetId) }) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Remove $label from the Smart Stack",
                            tint = scheme.error,
                        )
                    }
                }
                StackOrderArrow(
                    up = true,
                    description = "Move $label up",
                    enabled = index > 0,
                ) {
                    val moved = stackKeys.toMutableList().apply { add(index - 1, removeAt(index)) }
                    viewModel.setSmartStackOrder(moved.joinToString(","))
                }
                StackOrderArrow(
                    up = false,
                    description = "Move $label down",
                    enabled = index < stackKeys.lastIndex,
                ) {
                    val moved = stackKeys.toMutableList().apply { add(index + 1, removeAt(index)) }
                    viewModel.setSmartStackOrder(moved.joinToString(","))
                }
            }
        }
        AndleInfoNote(
            text = "Add any installed app's widget to the stack from the Home screen: long-press an empty area → Widgets → pick \"Smart Stack\" in the picker, then choose the widget. Added widgets rotate with the other cards and can be reordered or removed here.",
        )
    }
}

// ---------------------------------------------------------------- Status bar

@Composable
internal fun StatusBarSection(state: SettingsUiState, viewModel: SettingsViewModel) {
    val prefs = state.prefs
    AndleCard {
        AndleSwitchRow(
            title = "Show Andle status bar",
            subtitle = "Clock on the left; signal, Wi-Fi and battery on the right.",
            checked = prefs.showStatusBar,
            onCheckedChange = viewModel::setShowStatusBar,
            icon = AndleIcons.StatusBar,
        )
        AndleDivider()
        AndleSwitchRow(
            title = "Battery percentage",
            subtitle = "Shown inside the battery icon. When off, the battery icon stays visible without a number.",
            checked = prefs.batteryPercentage,
            onCheckedChange = viewModel::setBatteryPercentage,
            icon = AndleIcons.Battery,
        )
        AndleDivider()
        AndleChoiceField(
            title = "Clock style",
            options = listOf("Stacked", "Inline"),
            selectedIndex = if (prefs.clockStyle == "INLINE") 1 else 0,
            onSelect = { viewModel.setClockStyle(if (it == 0) "STACKED" else "INLINE") },
            subtitle = "Applied to the clock widget and the status bar clock.",
        )
    }
    AndleInfoNote(
        text = "Andle draws its own status bar on the Home screen from real device state (battery, Wi-Fi, mobile signal, airplane mode). Those indicators are Andle's own, not the system's. Outside the launcher, Android's system status bar remains in control; a third-party launcher cannot replace it across all apps.",
    )
}

// ---------------------------------------------------------------- Navigation

@Composable
internal fun NavigationSection(state: SettingsUiState, viewModel: SettingsViewModel, onOpenConceal: () -> Unit) {
    val prefs = state.prefs
    val scheme = MaterialTheme.colorScheme
    AndleCard {
        AndleSectionHeader(title = "Gestures on Andle", subtitle = "Andle adds no navigation buttons of its own.")
        Spacer(Modifier.height(10.dp))
        GesturesCard()
    }
    AndleCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon = AndleIcons.Lock, tint = scheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(text = "Conceal", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Text(
                    text = "Encrypted private vault. Swipe up with two fingers on the Home screen to open it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        AndlePillButton(text = "Open Conceal", onClick = onOpenConceal, filled = false)
    }
    AndleCard {
        AndleSwitchRow(
            title = "Show Dynamic Bar",
            subtitle = "Live activities around the front camera: hotspot, notifications, music and charging.",
            checked = prefs.dynamicPortEnabled,
            onCheckedChange = viewModel::setDynamicPortEnabled,
            icon = AndleIcons.Island,
        )
    }
    AndleInfoNote(
        text = "Android owns system navigation and the native notification shade: Back, Home, Recents, edge gestures and the Quick Settings pull-down all come from Android, and Andle neither draws nor replaces them.\n\nOn Andle's own screens:\n• Swipe up on Home to open the Categories page that follows the app pages; swipe up again on any layer to return Home.\n• Swipe up with two fingers on Home to open Conceal.\n• Android's Back closes the top-most Andle layer (folder, edit mode, or returns to the first page).",
    )
}

// ---------------------------------------------------------------- Categories

@Composable
internal fun CategoriesSection(state: SettingsUiState, viewModel: SettingsViewModel) {
    val prefs = state.prefs
    val scheme = MaterialTheme.colorScheme
    val hiddenKeys = remember(prefs.hiddenApps) {
        com.andle.core.data.prefs.decodeAppKeyList(prefs.hiddenApps)
    }
    val hiddenApps = remember(state.apps, hiddenKeys) {
        state.apps.filter { it.appKey in hiddenKeys }.sortedBy { it.label.lowercase() }
    }
    AndleCard {
        AndleSwitchRow(
            title = "Adaptive suggestions",
            subtitle = "Suggests up to four apps using local usage signals and the time of day.",
            checked = prefs.suggestionsEnabled,
            onCheckedChange = viewModel::setSuggestionsEnabled,
            icon = AndleIcons.Library,
        )
        AndleSwitchRow(
            title = "Recently used apps",
            subtitle = "Powers the recently used row on the Categories page. Android keeps its own system Recents screen.",
            checked = prefs.recentAppsEnabled,
            onCheckedChange = viewModel::setRecentAppsEnabled,
        )
        AndleSwitchRow(
            title = "Suggestions in Categories",
            checked = prefs.showSuggestionsInLibrary,
            onCheckedChange = viewModel::setShowSuggestionsInLibrary,
        )
        AndleSwitchRow(
            title = "Recently used row in Categories",
            checked = prefs.showRecentsRowInLibrary,
            onCheckedChange = viewModel::setShowRecentsRowInLibrary,
        )
        AndleSliderRow(
            title = "Recents list size",
            valueText = "${prefs.recentsMaxCount}",
            value = prefs.recentsMaxCount.toFloat(),
            valueRange = 6f..24f,
            onValueChange = { viewModel.setRecentsMaxCount(it.roundToInt()) },
        )
        AndleDivider()
        AndleSwitchRow(
            title = "Search app package names",
            subtitle = "Also match package names such as com.example when searching Categories.",
            checked = prefs.searchMatchesPackages,
            onCheckedChange = viewModel::setSearchMatchesPackages,
        )
    }

    AndleCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon = AndleIcons.EyeOff, tint = scheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(text = "Hidden apps", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Text(
                    text = if (hiddenApps.isEmpty()) {
                        "No apps are hidden. Long-press an app on Home or in Categories and choose \"Hide app\"."
                    } else {
                        "${hiddenApps.size} hidden from Home, the app pages, Categories, search and suggestions"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            if (hiddenApps.isNotEmpty()) {
                AndlePillButton(text = "Show all", onClick = viewModel::unhideAllApps, filled = false)
            }
        }
        hiddenApps.forEach { app ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(scheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = app.label.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSecondaryContainer,
                    )
                }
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
                        text = app.packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                AndlePillButton(
                    text = "Show",
                    onClick = { viewModel.unhideApp(app.appKey) },
                    filled = false,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        AndleInfoNote(
            text = "Hidden apps stay installed and keep their data; they are only removed from Andle's Home pages, the Categories page and search. Restore one at any time with \"Show\".",
        )
    }

    AndleCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon = AndleIcons.Shield, tint = scheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(text = "Usage access", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Text(
                    text = if (state.permissions.hasUsageAccess) "Granted — usage is read live from Android" else "Not granted — suggestions and recents stay off",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            AndlePillButton(
                text = if (state.permissions.hasUsageAccess) "Manage" else "Allow",
                onClick = viewModel::openUsageAccess,
                filled = false,
            )
        }
        Spacer(Modifier.height(8.dp))
        AndleValueRow(
            title = "Clear local usage data",
            subtitle = "Drops Andle's in-memory usage cache immediately.",
            value = "Clear",
            onClick = viewModel::clearLocalUsage,
        )
        AndleInfoNote(
            text = "Andle never stores or uploads usage history. Suggestions are computed on-device from Android's UsageStatsManager and work offline. Categories are detected automatically from app metadata and can be corrected in Categories by long-pressing an app.",
        )
    }
}

// ---------------------------------------------------------------- Privacy

@Composable
internal fun PrivacySection(state: SettingsUiState, viewModel: SettingsViewModel) {
    val permissions = state.permissions
    AndleCard {
        AndleSectionHeader(
            title = "Permissions dashboard",
            subtitle = "Every permission Andle can ask for, what it is used for, and its status.",
        )
    }
    PermissionCard(
        title = "Default launcher (Home role)",
        description = "Lets Andle act as your home screen and host real Android widgets. Required for widgets.",
        granted = permissions.isDefaultLauncher,
        actionLabel = if (permissions.isDefaultLauncher) "Manage" else "Set as default",
        onAction = viewModel::requestDefaultLauncher,
    )
    PermissionCard(
        title = "Notification access",
        description = "Lets Andle show, group and dismiss notifications in its panel. Contents stay in memory and are never stored or uploaded.",
        granted = permissions.hasNotificationAccess,
        actionLabel = if (permissions.hasNotificationAccess) "Manage" else "Allow",
        onAction = viewModel::openNotificationAccess,
    )
    PermissionCard(
        title = "Display over other apps",
        description = "Draws the floating Side Dock handle on top of other apps. Never used for anything else; no Accessibility Service is used.",
        granted = permissions.hasOverlay,
        actionLabel = if (permissions.hasOverlay) "Manage" else "Allow",
        onAction = viewModel::openOverlayAccess,
    )
    PermissionCard(
        title = "Usage access",
        description = "Reads recent and frequent app launches from Android to power suggestions and Andle's Recents. Read live, never stored.",
        granted = permissions.hasUsageAccess,
        actionLabel = if (permissions.hasUsageAccess) "Manage" else "Allow",
        onAction = viewModel::openUsageAccess,
    )
    PermissionCard(
        title = "Modify system settings",
        description = "Allows Andle's brightness and auto-rotate tiles to change those settings directly.",
        granted = permissions.hasWriteSettings,
        actionLabel = if (permissions.hasWriteSettings) "Manage" else "Allow",
        onAction = viewModel::openWriteSettings,
    )

    AndleCard {
        Text(text = "Privacy controls", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        AndleSwitchRow(
            title = "Adaptive suggestions",
            checked = state.prefs.suggestionsEnabled,
            onCheckedChange = viewModel::setSuggestionsEnabled,
        )
        AndleSwitchRow(
            title = "Recently used apps",
            checked = state.prefs.recentAppsEnabled,
            onCheckedChange = viewModel::setRecentAppsEnabled,
        )
        AndleSwitchRow(
            title = "Notification history",
            checked = state.prefs.notificationHistory,
            onCheckedChange = viewModel::setNotificationHistory,
        )
        AndleValueRow(
            title = "Clear local usage data",
            value = "Clear",
            onClick = viewModel::clearLocalUsage,
        )
        AndleInfoNote(
            text = "Andle stores settings, layouts and themes locally on this device. There is no analytics, no account and no usage upload. The only network request is the optional weather forecast for the city you type, sent to Open-Meteo. If you revoke a permission, the related feature turns off and the rest of Andle keeps working.",
        )
    }
}

@Composable
private fun PermissionCard(
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AndleCard(containerColor = if (granted) scheme.surfaceContainerLow else scheme.surface) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(
                icon = AndleIcons.Shield,
                tint = if (granted) scheme.primary else scheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Text(text = description, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            AndleBadge(
                text = if (granted) "Granted" else "Off",
                containerColor = if (granted) scheme.primary else scheme.secondaryContainer,
                contentColor = if (granted) scheme.onPrimary else scheme.onSecondaryContainer,
            )
        }
        Spacer(Modifier.height(10.dp))
        AndlePillButton(text = actionLabel, onClick = onAction, filled = false)
    }
}

// ---------------------------------------------------------------- Backup

@Composable
internal fun BackupSection(state: SettingsUiState, viewModel: SettingsViewModel) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var pendingJson by remember { mutableStateOf<String?>(null) }
    var localStatus by remember { mutableStateOf<String?>(null) }

    val createLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val json = pendingJson
        pendingJson = null
        if (uri == null || json == null) return@rememberLauncherForActivityResult
        val saved = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { stream -> stream.write(json.toByteArray(Charsets.UTF_8)) }
            true
        }.getOrDefault(false)
        localStatus = if (saved) {
            "Backup saved. Keep the file safe — it contains your layout, themes and preferences."
        } else {
            "Couldn't write the backup file."
        }
    }

    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val raw = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
        if (raw == null) {
            localStatus = "Couldn't read that file."
        } else {
            viewModel.importBackup(raw) { ok ->
                localStatus = if (ok) "Backup restored. Your layout, themes and preferences were replaced." else null
            }
        }
    }

    AndleCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon = AndleIcons.Database, tint = scheme.primary)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(text = "Export configuration", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Text(
                    text = "Home pages, items, folders, dock, saved themes, category corrections and every preference.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        AndlePillButton(
            text = "Export backup (.json)",
            onClick = {
                viewModel.exportBackup { json ->
                    if (json != null) {
                        pendingJson = json
                        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                        createLauncher.launch("andle-backup-$stamp.json")
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }

    AndleCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon = AndleIcons.Database, tint = scheme.tertiary)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(text = "Restore configuration", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Text(
                    text = "Pick an Andle backup file. Current layout, themes and preferences are replaced.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        AndlePillButton(
            text = "Choose backup file",
            onClick = { openLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
            filled = false,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    localStatus?.let { text ->
        AndleInfoNote(text = text)
    }

    AndleInfoNote(
        text = "Backups are created with Android's Storage Access Framework, so you choose where the file goes. Widgets are not restored because their data belongs to each widget provider: re-add widgets after restoring. Notification contents and usage history are never included.",
    )
}

// ---------------------------------------------------------------- About

@Composable
internal fun AboutSection(state: SettingsUiState, viewModel: SettingsViewModel, onOpenSetup: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    AndleCard {
        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            AndleLogo(size = 76.dp)
            Spacer(Modifier.height(12.dp))
            Text(text = "Andle OS", style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface)
            Text(
                text = "Version ${state.versionName} · build ${state.versionCode}",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Text(text = "com.andle.launcher", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Andle OS is made in Nigeria by Dbuili Technologies Inc.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
    }
    AndleCard {
        AndleValueRow(
            title = "Setup assistant",
            subtitle = "Revisit onboarding steps, permissions and defaults.",
            value = "Open",
            onClick = { onOpenSetup() },
            icon = AndleIcons.Navigation,
        )
        AndleDivider()
        AndleValueRow(
            title = "Send feedback",
            subtitle = "Opens your email app addressed to andle@gmail.com.",
            value = "Email",
            onClick = {
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:andle@gmail.com")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            },
            icon = AndleIcons.Bell,
        )
    }
    AndleCard {
        Text(text = "Developer", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        Text(
            text = "Andle OS is an original native Android launcher built with Kotlin, Jetpack Compose, Material 3, Room, DataStore, Hilt, Coroutines and WorkManager. Interface, icon set, theme engine and launcher logic are original to Andle; no other product's assets or code are used.",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Text(text = "Updates", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        Text(
            text = "Andle doesn't run a background update service. Install new versions from the APK you receive; your layout and settings persist across updates.",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Text(text = "Help", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        Text(
            text = "Start with the Setup assistant to make Andle your default launcher, then open Privacy & Permissions to see what each optional permission unlocks.",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StackOrderArrow(
    up: Boolean,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (enabled) 0.8f else 0.3f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (up) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
            contentDescription = description,
            tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = if (enabled) 1f else 0.35f),
        )
    }
}
