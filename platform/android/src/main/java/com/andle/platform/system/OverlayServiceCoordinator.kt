package com.andle.platform.system

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.andle.core.data.prefs.AndlePreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the lifecycle of Andle's floating overlays (Side Dock, and later any other overlay service)
 * relative to Android's Home role.
 *
 * Rules:
 * - an overlay only runs while the user enabled it AND (Andle is the default Home app OR Andle is
 *   in the foreground). A normal app cannot start a foreground service from the background, and
 *   overlays left behind by a launcher that is no longer Home would duplicate another launcher's
 *   own floating bars;
 * - switching the default Home app away from Andle stops Andle's overlays, so they can never
 *   linger beside another launcher's overlays;
 * - Andle never touches another application's overlays or services; the settings screen only
 *   links to Android's own "Display over other apps" screen so the user can decide.
 */
@Singleton
class OverlayServiceCoordinator @Inject constructor(
    @ApplicationContext context: Context,
    private val preferencesRepository: AndlePreferencesRepository,
    private val sideDockController: com.andle.platform.sidedock.SideDockController,
    private val dynamicBarController: com.andle.platform.dynamicbar.DynamicBarController,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val roleManager: RoleManager? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) appContext.getSystemService(RoleManager::class.java) else null

    private val _isDefaultHome = MutableStateFlow(readDefaultHome())
    val isDefaultHome: StateFlow<Boolean> = _isDefaultHome.asStateFlow()

    private val foreground = MutableStateFlow(false)
    private var observing = false

    /**
     * Called from MainActivity.onStart. The app is visible, so foreground service starts are allowed,
     * and the Home role is re-checked every time the launcher comes to the front (including after
     * returning from Android's default-app screen) as well as when a HOME intent arrives.
     */
    fun onForeground() {
        foreground.value = true
        startObserving()
        refreshRole()
    }

    /** Called from MainActivity.onStop. Overlays keep running only while Andle is the default Home. */
    fun onBackground() {
        refreshRole()
        foreground.value = false
    }

    private fun startObserving() {
        if (observing) return
        observing = true
        scope.launch {
            combine(
                preferencesRepository.preferences
                    .map { it.sideDockEnabled to it.dynamicPortEnabled }
                    .distinctUntilChanged(),
                _isDefaultHome,
                foreground,
            ) { (sideDockEnabled, dynamicBarEnabled), defaultHome, isForeground ->
                val allowed = defaultHome || isForeground
                (sideDockEnabled && allowed) to (dynamicBarEnabled && allowed)
            }.collect { (sideDockActive, dynamicBarActive) ->
                // Side Dock and Dynamic Bar are independent services with their own windows.
                sideDockController.sync(sideDockActive)
                dynamicBarController.sync(dynamicBarActive)
            }
        }
    }

    fun refreshRole() {
        _isDefaultHome.value = readDefaultHome()
    }

    private fun readDefaultHome(): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = appContext.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        resolved?.activityInfo?.packageName == appContext.packageName
    }.getOrDefault(false)

    private companion object {
        const val TAG = "AndleOverlays"
    }
}
