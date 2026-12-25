package com.andle.launcher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.andle.platform.system.OverlayServiceCoordinator
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableSharedFlow
import javax.inject.Inject

/**
 * Single activity for the Andle launcher: Home, App Library, Settings and the Setup assistant
 * are Compose destinations inside it. The Home destination shows the system wallpaper behind
 * transparent Compose surfaces.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var overlayCoordinator: OverlayServiceCoordinator

    private val homeEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AndleApp(homeEvents = homeEvents)
        }
    }

    override fun onStart() {
        super.onStart()
        // Overlay services (Side Dock) follow the launcher lifecycle and the Home role.
        overlayCoordinator.onForeground()
    }

    override fun onStop() {
        overlayCoordinator.onBackground()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val isHome = intent.hasCategory(Intent.CATEGORY_HOME) || intent.action == Intent.ACTION_MAIN
        if (isHome) {
            // Pressing Home is also the moment the default Home app can have changed.
            overlayCoordinator.onForeground()
            homeEvents.tryEmit(Unit)
        }
    }
}
