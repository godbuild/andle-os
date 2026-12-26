package com.andle.feature.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.andle.core.common.model.InstalledApp
import com.andle.core.common.wallpaper.BuiltInWallpapers
import com.andle.core.data.prefs.AndlePreferencesRepository
import com.andle.core.designsystem.components.AndleCard
import com.andle.core.designsystem.components.AndleDivider
import com.andle.core.designsystem.components.AndleFilterChip
import com.andle.core.designsystem.components.AndleIcons
import com.andle.core.designsystem.components.AndleInfoNote
import com.andle.core.designsystem.components.AndlePillButton
import com.andle.core.designsystem.components.AndleSectionHeader
import com.andle.core.designsystem.components.AndleSwitchRow
import com.andle.core.designsystem.components.AndleValueRow
import com.andle.core.designsystem.components.IconTile
import com.andle.platform.apps.AppRepository
import com.andle.platform.dynamicbar.DynamicBarController
import com.andle.platform.system.FloatingWindowManager
import com.andle.platform.system.NOT_SUPPORTED_BY_DEVICE
import com.andle.platform.system.PermissionRepository
import com.andle.platform.system.SplitCapability
import com.andle.platform.system.SplitLaunchResult
import com.andle.platform.system.SplitScreenManager
import com.andle.platform.wallpaper.DepthEffectResult
import com.andle.platform.wallpaper.WallpaperController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject

// ================================================================ Wallpaper

data class WallpaperUiState(
    val wallpaperId: String = BuiltInWallpapers.SYSTEM_ID,
    val preview: Bitmap? = null,
    val hasCustom: Boolean = false,
    val hasDepth: Boolean = false,
    val busy: Boolean = false,
    val message: String? = null,
)

@HiltViewModel
class WallpaperViewModel @Inject constructor(
    private val preferencesRepository: AndlePreferencesRepository,
    private val wallpaperController: WallpaperController,
) : ViewModel() {

    private val _state = MutableStateFlow(WallpaperUiState())
    val state: StateFlow<WallpaperUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val initial = preferencesRepository.snapshot()
            _state.update { it.copy(wallpaperId = initial.wallpaperId) }
            loadPreview(initial.wallpaperId)
            preferencesRepository.preferences.collect { prefs ->
                if (prefs.wallpaperId != _state.value.wallpaperId) {
                    _state.update { it.copy(wallpaperId = prefs.wallpaperId) }
                    loadPreview(prefs.wallpaperId)
                }
            }
        }
    }

    private fun loadPreview(wallpaperId: String) {
        viewModelScope.launch {
            val preview = withContext(Dispatchers.IO) { wallpaperController.loadWallpaper(wallpaperId) }
            _state.update {
                it.copy(
                    preview = preview,
                    hasCustom = wallpaperController.hasCustomWallpaper(),
                    hasDepth = wallpaperController.hasDepthEffect(),
                )
            }
        }
    }

    fun applyBuiltIn(id: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, message = null) }
            val ok = wallpaperController.applyBuiltIn(id)
            _state.update {
                it.copy(
                    busy = false,
                    message = if (ok) {
                        "Wallpaper applied and set as your device wallpaper."
                    } else {
                        "Wallpaper selected for Andle. Android didn't let it change the system wallpaper."
                    },
                )
            }
            loadPreview(BuiltInWallpapers.builtInKey(id))
        }
    }

    fun applyCustom(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, message = null) }
            val ok = wallpaperController.applyCustom(uri)
            _state.update {
                it.copy(
                    busy = false,
                    message = if (ok) {
                        "Your photo was set as the wallpaper. You can now create a depth effect."
                    } else {
                        "That image couldn't be read. Try another photo."
                    },
                )
            }
            loadPreview(BuiltInWallpapers.CUSTOM_ID)
        }
    }

    fun useSystemWallpaper() {
        viewModelScope.launch {
            wallpaperController.applySystem()
            _state.update { it.copy(message = "Andle now shows Android's own wallpaper.") }
            loadPreview(BuiltInWallpapers.SYSTEM_ID)
        }
    }

    fun buildDepthEffect() {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, message = null) }
            val result = wallpaperController.buildDepthEffect()
            val message = when (result) {
                DepthEffectResult.Applied -> "Depth effect is on. The subject now overlaps the clock on your Home screen."
                DepthEffectResult.NoCustomWallpaper -> "Choose a custom photo first, then create the depth effect."
                is DepthEffectResult.Unavailable -> "${result.reason} The photo is used as a normal wallpaper instead."
            }
            _state.update { it.copy(busy = false, message = message) }
            loadPreview(BuiltInWallpapers.CUSTOM_ID)
        }
    }

    fun disableDepthEffect() {
        viewModelScope.launch {
            wallpaperController.disableDepthEffect()
            _state.update { it.copy(message = "Depth effect turned off.") }
            loadPreview(BuiltInWallpapers.CUSTOM_ID)
        }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }
}

@Composable
internal fun WallpaperSection(viewModel: WallpaperViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.applyCustom(uri)
    }

    AndleCard {
        AndleSectionHeader(title = "Live preview", subtitle = "Shown on the Home screen and set as the device wallpaper.")
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(scheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            val bitmap = state.preview
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Wallpaper preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
            } else {
                Text(
                    text = "Using Android's own wallpaper",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }

    state.message?.let { text -> AndleInfoNote(text = text) }

    AndleCard {
        Text(text = "Built-in wallpapers", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 2.dp)) {
            items(BuiltInWallpapers.all, key = { it.id }) { wallpaper ->
                val selected = state.wallpaperId == BuiltInWallpapers.builtInKey(wallpaper.id)
                AndleFilterChip(
                    text = wallpaper.name,
                    selected = selected,
                    onClick = { viewModel.applyBuiltIn(wallpaper.id) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        AndlePillButton(
            text = "Use Android's wallpaper",
            onClick = viewModel::useSystemWallpaper,
            filled = false,
            enabled = !state.busy,
        )
    }

    AndleCard {
        Text(text = "Custom wallpaper", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        Text(
            text = "Pick a photo from this device. It is copied into Andle's private storage, scaled and cropped to fit your screen.",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        AndlePillButton(
            text = if (state.hasCustom) "Choose a different photo" else "Choose a photo",
            onClick = { pickImage.launch(arrayOf("image/*")) },
            enabled = !state.busy,
        )
    }

    AndleCard {
        Text(text = "Depth effect", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        Text(
            text = "Andle separates the subject from the background on this device and lets the subject overlap the clock — like the wallpapers on a TECNO CAMON 50 Pro. If no clear subject is found, the photo stays a normal wallpaper.",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AndlePillButton(
                text = if (state.hasDepth) "Rebuild depth effect" else "Create depth effect",
                onClick = viewModel::buildDepthEffect,
                enabled = state.hasCustom && !state.busy,
                modifier = Modifier.weight(1f),
            )
            if (state.hasDepth) {
                AndlePillButton(
                    text = "Turn off",
                    onClick = viewModel::disableDepthEffect,
                    filled = false,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (!state.hasCustom) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Choose a custom photo first. The built-in wallpapers have no subject to lift.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

// ================================================================ Dynamic Bar

data class DynamicBarSettingsState(
    val enabled: Boolean = true,
    val overlayAllowed: Boolean = false,
    val running: Boolean = false,
    val notificationAccess: Boolean = false,
    val permissionMessage: String? = null,
)

@HiltViewModel
class DynamicBarSettingsViewModel @Inject constructor(
    private val preferencesRepository: AndlePreferencesRepository,
    private val dynamicBarController: DynamicBarController,
    private val permissionRepository: PermissionRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(DynamicBarSettingsState())
    val state: StateFlow<DynamicBarSettingsState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                _state.update { it.copy(enabled = prefs.dynamicPortEnabled) }
            }
        }
        viewModelScope.launch {
            dynamicBarController.running.collect { running -> _state.update { it.copy(running = running) } }
        }
        refresh()
    }

    fun refresh() {
        val permissions = permissionRepository.current()
        _state.update {
            it.copy(
                overlayAllowed = dynamicBarController.canDrawOverlays(),
                notificationAccess = permissions.hasNotificationAccess,
            )
        }
        dynamicBarController.sync(_state.value.enabled)
    }

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setDynamicPortEnabled(enabled)
            _state.update { it.copy(enabled = enabled) }
            val allowed = dynamicBarController.canDrawOverlays()
            if (enabled && allowed) dynamicBarController.start() else if (!enabled) dynamicBarController.stop()
            if (enabled && !allowed) {
                _state.update {
                    it.copy(
                        permissionMessage = "Grant \"Display over other apps\" to keep the bar visible above every app. Until then it shows inside Andle's own screens.",
                    )
                }
            } else {
                _state.update { it.copy(permissionMessage = null) }
            }
        }
    }

    fun openOverlaySettings() {
        permissionRepository.openSystemScreen(permissionRepository.overlayIntent())
    }

    fun openNotificationAccess() {
        permissionRepository.openSystemScreen(permissionRepository.notificationAccessIntent())
    }
}

@Composable
internal fun DynamicBarSettingsSection(viewModel: DynamicBarSettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme

    AndleCard(containerColor = if (state.overlayAllowed) scheme.surfaceContainerLow else scheme.errorContainer.copy(alpha = 0.35f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon = AndleIcons.Island, tint = if (state.overlayAllowed) scheme.primary else scheme.error)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(text = "Dynamic Bar around the camera", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Text(
                    text = when {
                        !state.enabled -> "Turned off"
                        state.running -> "Showing over other apps"
                        state.overlayAllowed -> "Starting…"
                        else -> "Showing inside Andle only"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        if (!state.overlayAllowed) {
            Spacer(Modifier.height(10.dp))
            AndlePillButton(
                text = "Grant display-over-other-apps access",
                onClick = viewModel::openOverlaySettings,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    AndleCard {
        AndleSwitchRow(
            title = "Enable Dynamic Bar",
            subtitle = "A black capsule that frames the front camera cutout with theme-coloured icons.",
            checked = state.enabled,
            onCheckedChange = viewModel::setEnabled,
            icon = AndleIcons.Island,
        )
        state.permissionMessage?.let { text ->
            Spacer(Modifier.height(8.dp))
            AndleInfoNote(text = text)
        }
    }

    AndleCard {
        AndleSectionHeader(
            title = "What the bar shows",
            subtitle = "Real device state only — several activities cycle automatically with a small dot showing more are waiting.",
        )
        Spacer(Modifier.height(8.dp))
        ValuedInfo("Hotspot", "Hotspot icon on one side, connected devices on the other when Android exposes the count. Tap for hotspot settings.")
        AndleDivider()
        ValuedInfo("App notifications", "The app's icon on one side and its live notification count on the other. Clearing them in Android's native shade resets the count.")
        AndleDivider()
        ValuedInfo("Music", "Music icon on one side, album cover on the other. Expand for title, artist and playback controls.")
        AndleDivider()
        ValuedInfo("Charging", "Charging, fully charged, low battery and battery level changes.")
    }

    AndleCard {
        AndleSwitchRow(
            title = "Notification access",
            subtitle = if (state.notificationAccess) {
                "Granted. Notification counts and media controls are available."
            } else {
                "Needed for app notification counts and music controls. Tap to open Android's notification access screen."
            },
            checked = state.notificationAccess,
            onCheckedChange = { viewModel.openNotificationAccess() },
            icon = AndleIcons.Bell,
        )
    }

    AndleInfoNote(
        text = "The bar sits on an overlay window that is only as large as the bar itself and is not focusable, so touches anywhere else go to the app underneath and Android's native notification shade, Quick Settings and Back gesture keep working. The old timer and stopwatch have been removed. Connected-device counts and hotspot toggling are limited by Android: the bar opens the system hotspot screen instead of pretending to toggle it.",
    )
}

@Composable
private fun ValuedInfo(title: String, body: String) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
        Text(text = body, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
}

// ================================================================ Conceal

@Composable
internal fun ConcealSettingsSection(onOpenConceal: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    AndleCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon = AndleIcons.Lock, tint = scheme.primary, size = 42)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(text = "Conceal vault", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Text(
                    text = "AES-256-GCM encrypted pictures, audio, videos and documents in app-private storage. Unlock with a PIN or pattern; recovery question after five wrong attempts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        AndlePillButton(text = "Open Conceal", onClick = onOpenConceal, modifier = Modifier.fillMaxWidth())
    }
    AndleInfoNote(
        text = "Conceal asks for your device biometric or screen lock before it is set up or changed, and again for every unlock. On the Home screen, swipe up with two fingers to open it. Concealed files never appear in the app library, suggestions or anywhere else in Andle.",
    )
}

// ================================================================ Split Screen

data class SplitScreenSettingsState(
    val deviceSupported: Boolean = true,
    val apps: List<InstalledApp> = emptyList(),
    val selected: List<String> = emptyList(),
    val message: String? = null,
    val detail: String = "",
)

@HiltViewModel
class SplitScreenSettingsViewModel @Inject constructor(
    private val splitScreenManager: SplitScreenManager,
    private val appRepository: AppRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(SplitScreenSettingsState(deviceSupported = splitScreenManager.deviceSupportsSplit()))
    val state: StateFlow<SplitScreenSettingsState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            appRepository.installedApps.collect { apps ->
                val capable = apps.filter { it.packageName != appRepository.packageName && splitScreenManager.appSupportsMultiWindow(it.appKey) }
                _state.update { it.copy(apps = capable) }
            }
        }
    }

    fun toggle(appKey: String) {
        _state.update { current ->
            val next = when {
                appKey in current.selected -> current.selected - appKey
                current.selected.size >= 2 -> listOf(current.selected.last(), appKey)
                else -> current.selected + appKey
            }
            current.copy(selected = next, message = null)
        }
    }

    fun start() {
        val current = _state.value
        val keys = current.selected
        if (keys.size != 2) return
        val capability: SplitCapability = splitScreenManager.capability(keys[0], keys[1])
        if (!capability.isSupported) {
            _state.update { it.copy(message = capability.message, detail = capability.detail) }
            return
        }
        val first = current.apps.firstOrNull { it.appKey == keys[0] }?.label ?: "First app"
        val second = current.apps.firstOrNull { it.appKey == keys[1] }?.label ?: "Second app"
        when (splitScreenManager.launchSplit(keys[0], keys[1])) {
            SplitLaunchResult.REQUESTED -> _state.update {
                it.copy(message = "Asked Android to place $first and $second side by side. Whether they split depends on this device and the apps.", detail = "")
            }
            SplitLaunchResult.UNSUPPORTED -> _state.update { it.copy(message = NOT_SUPPORTED_BY_DEVICE, detail = capability.detail) }
            SplitLaunchResult.FAILED -> _state.update { it.copy(message = "One of the selected apps couldn't be launched.", detail = "") }
        }
    }
}

@Composable
internal fun SplitScreenSettingsSection(viewModel: SplitScreenSettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme

    if (!state.deviceSupported) {
        AndleCard(containerColor = scheme.errorContainer.copy(alpha = 0.4f)) {
            IconTile(icon = AndleIcons.Grid, tint = scheme.error)
            Spacer(Modifier.height(10.dp))
            Text(text = NOT_SUPPORTED_BY_DEVICE, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            Text(
                text = "This is a low-RAM device, so Android does not offer split-screen here.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        return
    }

    state.message?.let { message ->
        AndleInfoNote(text = if (state.detail.isBlank()) message else "$message ${state.detail}")
    }

    AndleCard {
        AndleSectionHeader(title = "Side-by-side apps", subtitle = "Pick two apps that declare multi-window support, then ask Android to split them.")
        Spacer(Modifier.height(8.dp))
        state.apps.take(40).forEach { app ->
            val selected = app.appKey in state.selected
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) scheme.primary.copy(alpha = 0.14f) else scheme.surfaceContainerLow)
                    .clickable { viewModel.toggle(app.appKey) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (selected) {
                    Text(text = "Selected", style = MaterialTheme.typography.labelSmall, color = scheme.primary)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        AndlePillButton(
            text = "Start split screen",
            onClick = viewModel::start,
            enabled = state.selected.size == 2,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    AndleInfoNote(
        text = "Split-screen uses Android's public multi-window APIs (adjacent launch with launch bounds). Andle checks the device and each app's manifest first and never fakes a split that Android didn't accept.",
    )
}

// ================================================================ Floating Windows

data class FloatingWindowsState(
    val supported: Boolean = false,
    val message: String = "",
    val detail: String = "",
    val pictureInPicture: Boolean = false,
    val lowRamDevice: Boolean = false,
    val apps: List<InstalledApp> = emptyList(),
    val lastResult: String? = null,
)

@HiltViewModel
class FloatingWindowsViewModel @Inject constructor(
    private val floatingWindowManager: FloatingWindowManager,
    appRepository: AppRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(FloatingWindowsState())
    val state: StateFlow<FloatingWindowsState> = _state.asStateFlow()

    init {
        val capability = floatingWindowManager.capability()
        _state.update {
            it.copy(
                supported = capability.supported,
                message = capability.message,
                detail = capability.detail,
                pictureInPicture = capability.pictureInPicture,
                lowRamDevice = capability.lowRamDevice,
            )
        }
        viewModelScope.launch {
            appRepository.installedApps.collect { apps ->
                _state.update { it.copy(apps = apps.filter { app -> app.packageName != appRepository.packageName }) }
            }
        }
    }

    fun openFloating(appKey: String, label: String) {
        val result = floatingWindowManager.launchFloating(appKey)
        _state.update {
            it.copy(
                lastResult = when (result) {
                    com.andle.platform.system.FloatingLaunchResult.REQUESTED ->
                        "Asked Android to open $label in a floating window."
                    com.andle.platform.system.FloatingLaunchResult.UNSUPPORTED -> NOT_SUPPORTED_BY_DEVICE
                    com.andle.platform.system.FloatingLaunchResult.FAILED -> "$label couldn't be opened."
                },
            )
        }
    }
}

@Composable
internal fun FloatingWindowsSection(viewModel: FloatingWindowsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme

    AndleCard(containerColor = if (state.supported) scheme.surfaceContainerLow else scheme.errorContainer.copy(alpha = 0.35f)) {
        IconTile(icon = AndleIcons.Widgets, tint = if (state.supported) scheme.primary else scheme.error)
        Spacer(Modifier.height(10.dp))
        if (state.supported) {
            Text(text = "Floating windows are supported", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            Text(text = state.detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        } else {
            Text(text = NOT_SUPPORTED_BY_DEVICE, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            Text(text = state.detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Picture-in-picture: ${if (state.pictureInPicture) "available on this device" else "not offered by this device"}",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
    }

    state.lastResult?.let { AndleInfoNote(text = it) }

    AndleCard {
        AndleSectionHeader(
            title = "Open an app in a floating window",
            subtitle = if (state.supported) {
                "Android opens the app in a small window using launch bounds."
            } else {
                "Selecting an app will tell you whether this device supports floating windows."
            },
        )
        Spacer(Modifier.height(8.dp))
        state.apps.take(30).forEach { app ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(scheme.surfaceContainerLow)
                    .clickable { viewModel.openFloating(app.appKey, app.label) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(text = "Open floating", style = MaterialTheme.typography.labelMedium, color = scheme.primary)
            }
        }
    }

    AndleInfoNote(
        text = "Freeform floating windows depend on the device: Android only allows them when the system enables freeform mode and does not restrict them on low-RAM devices. Andle detects this first, asks Android with public APIs only, and shows exactly \"$NOT_SUPPORTED_BY_DEVICE\" when it is unavailable.",
    )
}

// ================================================================ Updates

data class UpdatesState(
    val checking: Boolean = false,
    val latest: ReleaseInfo? = null,
    val message: String? = null,
)

data class ReleaseInfo(val tag: String, val name: String, val publishedAt: String, val url: String)

@HiltViewModel
class UpdatesViewModel @Inject constructor() : ViewModel() {
    private val _state = MutableStateFlow(UpdatesState())
    val state: StateFlow<UpdatesState> = _state.asStateFlow()

    fun checkLatest() {
        viewModelScope.launch {
            _state.update { it.copy(checking = true, message = null) }
            val release = withContext(Dispatchers.IO) { fetchLatestRelease() }
            _state.update {
                if (release != null) {
                    it.copy(checking = false, latest = release, message = "Latest release found: ${release.tag}")
                } else {
                    it.copy(checking = false, message = "Couldn't reach GitHub right now. Open the Releases page in your browser instead.")
                }
            }
        }
    }

    private fun fetchLatestRelease(): ReleaseInfo? = runCatching {
        val connection = (URL(RELEASES_API).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "AndleOS")
        }
        try {
            if (connection.responseCode !in 200..299) return null
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            ReleaseInfo(
                tag = json.optString("tag_name"),
                name = json.optString("name").ifBlank { json.optString("tag_name") },
                publishedAt = json.optString("published_at").take(10),
                url = json.optString("html_url").ifBlank { RELEASES_PAGE },
            )
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    companion object {
        const val RELEASES_PAGE = "https://github.com/godbuild/andle-os/releases"
        private const val RELEASES_API = "https://api.github.com/repos/godbuild/andle-os/releases/latest"
    }
}

@Composable
internal fun UpdatesSection(viewModel: UpdatesViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme

    AndleCard {
        Text(text = "Updates", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Users can check for new Andle OS releases by visiting GitHub and opening the Releases section.",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = UpdatesViewModel.RELEASES_PAGE,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.primary,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AndlePillButton(
                text = "Open Releases on GitHub",
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(UpdatesViewModel.RELEASES_PAGE)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
                modifier = Modifier.weight(1f),
            )
            AndlePillButton(
                text = if (state.checking) "Checking…" else "Check now",
                onClick = viewModel::checkLatest,
                enabled = !state.checking,
                filled = false,
                modifier = Modifier.weight(1f),
            )
        }
    }

    state.message?.let { AndleInfoNote(text = it) }
    state.latest?.let { release ->
        AndleCard {
            Text(text = release.name.ifBlank { release.tag }, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            Text(
                text = "Tag ${release.tag}" + if (release.publishedAt.isNotBlank()) " · published ${release.publishedAt}" else "",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            AndleValueRow(
                title = "Open this release",
                subtitle = release.url,
                value = "Open",
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                },
                icon = AndleIcons.Refresh,
            )
        }
    }

    AndleInfoNote(
        text = "Andle OS does not update itself in the background. New versions are installed manually from the Releases page, and your layout, settings and Conceal vault persist across updates.",
    )
}

// ================================================================ Feedback

@Composable
internal fun FeedbackSection() {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var subject by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var senderEmail by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }

    val appVersion = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.3.0"
        }.getOrDefault("1.3.0")
    }

    AndleCard {
        Text(text = "Send feedback to Dbuili Technologies", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        Text(
            text = "Feedback goes to andle@gmail.com. It is sent from your own email account — the address shown in your mail app — and Andle never reads your mail account.",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = senderEmail,
            onValueChange = { senderEmail = it.take(120) },
            label = { Text("Your email (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = subject,
            onValueChange = { subject = it.take(120) },
            label = { Text("Subject") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = message,
            onValueChange = { message = it.take(2000) },
            label = { Text("What would you like us to know?") },
            modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
        )
        Spacer(Modifier.height(10.dp))
        AndlePillButton(
            text = "Compose feedback email",
            onClick = {
                val body = buildString {
                    if (senderEmail.isNotBlank()) append("From: $senderEmail\n\n")
                    append(message.ifBlank { "(no message typed)" })
                    append("\n\n—\nAndle OS $appVersion on Android ${Build.VERSION.RELEASE} (${Build.MODEL})")
                }
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:andle@gmail.com")).apply {
                    putExtra(Intent.EXTRA_SUBJECT, subject.ifBlank { "Andle OS feedback" })
                    putExtra(Intent.EXTRA_TEXT, body)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val canSend = runCatching { context.packageManager.resolveActivity(intent, 0) }.getOrNull() != null &&
                    runCatching { context.startActivity(intent); true }.getOrDefault(false)
                if (!canSend) {
                    runCatching {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(
                            ClipData.newPlainText("Andle feedback", "To: andle@gmail.com\nSubject: ${subject.ifBlank { "Andle OS feedback" }}\n\n$body"),
                        )
                    }
                    status = "No email app could open, so the message was copied to your clipboard. Send it to andle@gmail.com from any mail app."
                } else {
                    status = "Your email app was opened addressed to andle@gmail.com. Tap send there to deliver it."
                }
            },
            enabled = message.isNotBlank() || subject.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
        status?.let { text ->
            Spacer(Modifier.height(8.dp))
            AndleInfoNote(text = text)
        }
    }
}

// ================================================================ Setup Assistant

@Composable
internal fun SetupAssistantSection(onOpenSetup: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    AndleCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon = AndleIcons.Navigation, tint = scheme.tertiary, size = 42)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(text = "Setup assistant", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Text(
                    text = "Replay the guided tour: default launcher, permissions, navigation and appearance.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        AndlePillButton(text = "Replay setup assistant", onClick = onOpenSetup, modifier = Modifier.fillMaxWidth())
    }
    AndleInfoNote(
        text = "Replaying never resets Andle OS: your settings, home-screen arrangements, widgets, Dock contents and Conceal vault all stay exactly as they are. The assistant simply walks through the steps again and ends on your existing Home screen.",
    )
}
