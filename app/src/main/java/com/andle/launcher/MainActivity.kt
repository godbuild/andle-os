package com.andle.launcher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * Single activity for the Andle launcher: Home, App Library, Settings and the Setup assistant
 * are Compose destinations inside it. The Home destination shows the system wallpaper behind
 * transparent Compose surfaces.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val homeEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AndleApp(homeEvents = homeEvents)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val isHome = intent.hasCategory(Intent.CATEGORY_HOME) || intent.action == Intent.ACTION_MAIN
        if (isHome) {
            homeEvents.tryEmit(Unit)
        }
    }
}
