package com.andle.launcher

import android.app.Activity
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.andle.core.common.model.ThemeMode
import com.andle.core.designsystem.components.AndleLogo
import com.andle.core.designsystem.theme.AndleMotion
import com.andle.core.designsystem.theme.AndleTheme
import com.andle.core.designsystem.theme.LocalMotionScale
import com.andle.feature.applibrary.AppLibraryScreen
import com.andle.feature.conceal.ConcealScreen
import com.andle.feature.home.DynamicBarHost
import com.andle.feature.home.HomeScreen
import com.andle.feature.settings.SettingsScreen
import com.andle.feature.settings.SettingsSection
import com.andle.feature.setup.SetupScreen
import kotlinx.coroutines.flow.Flow

@Composable
fun AndleApp(
    homeEvents: Flow<Unit>,
    rootViewModel: RootViewModel = hiltViewModel(),
) {
    val prefs by rootViewModel.prefs.collectAsStateWithLifecycle()
    val startDestination by rootViewModel.startDestination.collectAsStateWithLifecycle()
    val dynamicBarRunning by rootViewModel.dynamicBarRunning.collectAsStateWithLifecycle()
    val pendingRoute by rootViewModel.pendingRoute.collectAsStateWithLifecycle()
    val themeMode = ThemeMode.fromKey(prefs.themeMode)
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    AndleTheme(
        themeMode = themeMode,
        paletteId = prefs.accentId,
        fontId = prefs.fontId,
        transparency = prefs.transparency,
    ) {
        val start = startDestination
        if (start == null) {
            Box(
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) {
                AndleLogo(size = 76.dp)
            }
            return@AndleTheme
        }

        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val route = backStackEntry?.destination?.route
        val onHome = route == Routes.HOME
        val view = LocalView.current
        val context = LocalContext.current
        var systemMotionScale by remember { mutableFloatStateOf(1f) }

        // Android's "Remove animations" accessibility setting is the animator duration scale;
        // follow it live so Andle never animates when the system asks for no motion.
        DisposableEffect(context) {
            val resolver = context.contentResolver
            fun readScale() {
                systemMotionScale = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
            }
            readScale()
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    readScale()
                }
            }
            runCatching {
                resolver.registerContentObserver(
                    Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
                    false,
                    observer,
                )
            }
            onDispose { runCatching { resolver.unregisterContentObserver(observer) } }
        }
        val motionScale = if (prefs.reduceMotion) 0f else systemMotionScale.coerceIn(0f, 1f)

        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            val lightSystemBars = !onHome && !dark
            controller.isAppearanceLightStatusBars = lightSystemBars
            controller.isAppearanceLightNavigationBars = lightSystemBars
        }

        LaunchedEffect(navController) {
            homeEvents.collect {
                if (rootViewModel.prefs.value.setupCompleted) {
                    navController.navigate(Routes.HOME) {
                        popUpTo(navController.graph.id) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
        }

        LaunchedEffect(pendingRoute, navController) {
            val destination = pendingRoute ?: return@LaunchedEffect
            navController.navigate(destination)
            rootViewModel.consumeNavigation()
        }

        CompositionLocalProvider(LocalMotionScale provides motionScale) {
        Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = start,
            enterTransition = { fadeIn(tween(AndleMotion.millis(200, motionScale))) },
            exitTransition = { fadeOut(tween(AndleMotion.millis(140, motionScale))) },
            popEnterTransition = { fadeIn(tween(AndleMotion.millis(200, motionScale))) },
            popExitTransition = { fadeOut(tween(AndleMotion.millis(140, motionScale))) },
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onOpenAppLibrary = { navController.navigate(Routes.APP_LIBRARY) },
                    onOpenConceal = { navController.navigate(Routes.CONCEAL) },
                    onOpenWallpaper = { navController.navigate(Routes.settingsSection(SettingsSection.WALLPAPER)) },
                    onOpenWeatherSettings = { navController.navigate(Routes.settingsSection(SettingsSection.WIDGETS)) },
                )
            }
            composable(Routes.APP_LIBRARY) {
                AppLibraryScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    sectionName = null,
                    onBack = { navController.popBackStack() },
                    onOpenSection = { section -> navController.navigate(Routes.settingsSection(section)) },
                    onOpenSetup = { navController.navigate(Routes.SETUP) },
                    onOpenConceal = { navController.navigate(Routes.CONCEAL) },
                )
            }
            composable(
                route = Routes.SETTINGS_SECTION,
                arguments = listOf(navArgument("section") { type = NavType.StringType }),
            ) { entry ->
                SettingsScreen(
                    sectionName = entry.arguments?.getString("section"),
                    onBack = { navController.popBackStack() },
                    onOpenSection = { section -> navController.navigate(Routes.settingsSection(section)) },
                    onOpenSetup = { navController.navigate(Routes.SETUP) },
                    onOpenConceal = { navController.navigate(Routes.CONCEAL) },
                )
            }
            composable(Routes.CONCEAL) {
                ConcealScreen(onClose = { navController.popBackStack() })
            }
            composable(Routes.SETUP) {
                SetupScreen(
                    onOpenHome = {
                        navController.navigate(Routes.HOME) {
                            popUpTo(navController.graph.id) { inclusive = true }
                        }
                    },
                    onExit = {
                        if (!navController.popBackStack()) {
                            navController.navigate(Routes.HOME) {
                                popUpTo(navController.graph.id) { inclusive = true }
                            }
                        }
                    },
                )
            }
        }
        // The Dynamic Bar sits around the front camera cutout. When the user granted "Display
        // over other apps", DynamicBarOverlayService draws it above every app (including Andle)
        // and this in-app host stays out of the way. It is hidden during the first-run Setup.
        if ((prefs.setupCompleted || route == Routes.HOME) && prefs.dynamicPortEnabled && !dynamicBarRunning) {
            DynamicBarHost(modifier = Modifier.fillMaxSize())
        }
        }
        }
    }
}
