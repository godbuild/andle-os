package com.andle.launcher

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import com.andle.feature.settings.SettingsSection
import com.andle.platform.sidedock.SideDockService
import com.andle.platform.system.OverlayServiceCoordinator
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableSharedFlow
import javax.inject.Inject

/**
 * Single activity for the Andle launcher: Home, the App Library page, Settings, Conceal and the
 * Setup assistant are Compose destinations inside it. It extends FragmentActivity so AndroidX
 * BiometricPrompt can ask for the device biometric or screen lock before Conceal is configured.
 */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var overlayCoordinator: OverlayServiceCoordinator

    private val rootViewModel: RootViewModel by viewModels()
    private val homeEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        setContent {
            AndleApp(homeEvents = homeEvents)
        }
    }

    override fun onStart() {
        super.onStart()
        // Overlay services (Side Dock, Dynamic Bar) follow the launcher lifecycle and the Home role.
        overlayCoordinator.onForeground()
    }

    override fun onStop() {
        overlayCoordinator.onBackground()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (handleIntent(intent)) return
        val isHome = intent.hasCategory(Intent.CATEGORY_HOME) || intent.action == Intent.ACTION_MAIN
        if (isHome) {
            // Pressing Home is also the moment the default Home app can have changed.
            overlayCoordinator.onForeground()
            homeEvents.tryEmit(Unit)
        }
    }

    /** The Side Dock's plus button opens Andle Settings on the Side Dock section. */
    private fun handleIntent(intent: Intent?): Boolean {
        if (intent?.getBooleanExtra(SideDockService.EXTRA_OPEN_SIDE_DOCK, false) != true) return false
        intent.removeExtra(SideDockService.EXTRA_OPEN_SIDE_DOCK)
        rootViewModel.requestNavigation(Routes.settingsSection(SettingsSection.SIDE_DOCK))
        return true
    }
}
