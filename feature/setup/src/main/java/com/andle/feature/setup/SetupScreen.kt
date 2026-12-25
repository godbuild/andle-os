package com.andle.feature.setup

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andle.core.common.model.ThemeMode
import com.andle.core.designsystem.components.AndleBadge
import com.andle.core.designsystem.components.AndleCard
import com.andle.core.designsystem.components.AndleChoiceField
import com.andle.core.designsystem.components.AndleFilterChip
import com.andle.core.designsystem.components.AndleIcons
import com.andle.core.designsystem.components.AndleInfoNote
import com.andle.core.designsystem.components.AndleLogo
import com.andle.core.designsystem.components.AndlePillButton
import com.andle.core.designsystem.components.AndleSliderRow
import com.andle.core.designsystem.components.AndleSwitchRow
import com.andle.core.designsystem.components.IconTile
import com.andle.core.designsystem.theme.AndlePalettes
import com.andle.core.designsystem.theme.AndleTheme
import com.andle.feature.settings.HomeGridPreviewCard
import com.andle.feature.settings.NavigationPreviewCard
import com.andle.feature.settings.ThemePreviewCard
import kotlin.math.roundToInt

@Composable
fun SetupScreen(
    onOpenHome: () -> Unit,
    onExit: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: SetupViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshPermissions()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler {
        if (!viewModel.back()) {
            if (onExit != null) onExit() else Unit
        }
    }

    Surface(modifier = modifier.fillMaxSize(), color = scheme.background) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AndleLogo(size = 34.dp, paletteId = state.prefs.accentId)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Andle OS setup",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${state.step + 1} / $SETUP_STEP_COUNT",
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                repeat(SETUP_STEP_COUNT) { index ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (index <= state.step) scheme.primary else scheme.surfaceVariant),
                    )
                }
            }

            AnimatedContent(
                targetState = state.step,
                transitionSpec = {
                    (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 } + fadeOut())
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                label = "setupStep",
            ) { step ->
                Column(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        when (step) {
                            0 -> WelcomeStep()
                            1 -> LauncherStep(state, viewModel)
                            2 -> PermissionStep(
                                title = "Notification access",
                                intro = "Andle's pull-down panel can list, group and dismiss your notifications only after Android grants notification access.",
                                cards = listOf(
                                    "What Andle uses it for" to "Showing your active notifications and media controls in the Andle panel, with a Clear all action.",
                                    "What Andle never does" to "It doesn't store notification contents, doesn't read them for anything else, and never uploads them.",
                                ),
                                grantedTitle = "Notification access is granted",
                                pendingTitle = "Notification access is off",
                                actionLabel = "Allow notification access",
                                granted = state.permissions.hasNotificationAccess,
                                onAction = viewModel::openNotificationAccess,
                                icon = AndleIcons.Bell,
                            )
                            3 -> PermissionStep(
                                title = "Display over other apps",
                                intro = "The floating Side Dock shows a slim handle on the screen edge while you use other apps. Android requires the \"Display over other apps\" overlay permission for that handle.",
                                cards = listOf(
                                    "What Andle uses it for" to "Only the Side Dock handle and its shortcut panel. Nothing else is ever drawn over other apps.",
                                    "What Andle never does" to "It doesn't use Accessibility Services to bypass permissions, and it doesn't read what's on your screen.",
                                ),
                                grantedTitle = "Overlay access is granted",
                                pendingTitle = "Overlay access is off — the Side Dock stays off",
                                actionLabel = "Allow display over other apps",
                                granted = state.permissions.hasOverlay,
                                onAction = viewModel::openOverlayAccess,
                                icon = AndleIcons.Sidebar,
                            )
                            4 -> PermissionStep(
                                title = "Usage access",
                                intro = "Usage access lets Andle suggest the apps you're likely to open and list recently used apps.",
                                cards = listOf(
                                    "What Andle uses it for" to "Reading recent app launches from Android's UsageStatsManager, live, to rank suggestions and fill Andle's Recents switcher.",
                                    "What Andle never does" to "It doesn't store or upload usage history. Suggestions work offline and you can turn them off or clear them anytime.",
                                ),
                                grantedTitle = "Usage access is granted",
                                pendingTitle = "Usage access is off — suggestions and recents stay hidden",
                                actionLabel = "Allow usage access",
                                granted = state.permissions.hasUsageAccess,
                                onAction = viewModel::openUsageAccess,
                                icon = AndleIcons.Library,
                            )
                            5 -> NavigationStep(state, viewModel)
                            6 -> AppearanceStep(state, viewModel)
                            7 -> HomeConfigStep(state, viewModel)
                            8 -> CompletionStep(state)
                            else -> WelcomeStep()
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (step == 8) {
                            AndlePillButton(
                                text = "Open Andle Home",
                                onClick = {
                                    viewModel.finish()
                                    onOpenHome()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (step > 0) {
                                    AndlePillButton(
                                        text = "Back",
                                        onClick = { viewModel.back() },
                                        filled = false,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                }
                                AndlePillButton(
                                    text = if (step == 0) "Get started" else "Continue",
                                    onClick = {
                                        if (step == 0) viewModel.next() else viewModel.next()
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (step in 2..4) {
                                Text(
                                    text = "Skip for now — you can allow this later in Andle Settings",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = scheme.primary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(50))
                                        .clickable { viewModel.next() }
                                        .padding(vertical = 10.dp),
                                )
                            }
                            if (step == 0 && onExit != null) {
                                Text(
                                    text = "Close setup",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = scheme.primary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(50))
                                        .clickable { onExit() }
                                        .padding(vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepTitle(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun WelcomeStep() {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .size(104.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(Brush.linearGradient(listOf(AndleTheme.colors.palette.navy, AndleTheme.colors.palette.primary))),
            contentAlignment = Alignment.Center,
        ) {
            AndleLogo(size = 84.dp)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Welcome to Andle OS",
            style = MaterialTheme.typography.headlineLarge,
            color = scheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "A polished launcher with its own identity: calm where you need it, deeply customizable where you want it.",
            style = MaterialTheme.typography.bodyLarge,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
    WelcomeCard(
        icon = AndleIcons.Grid,
        title = "A calm, fast home screen",
        text = "Rounded icons, a glass dock, a Smart Stack of live widgets and space for real Android widgets.",
    )
    WelcomeCard(
        icon = AndleIcons.Palette,
        title = "Deep customization",
        text = "Theme engine with palettes, dark mode, fonts, icon pack support, icon size, grid, spacing and folders.",
    )
    WelcomeCard(
        icon = AndleIcons.Shield,
        title = "Private by design",
        text = "Everything stays on this device. Optional permissions are explained first and can be skipped now and enabled later.",
    )
    AndleInfoNote(
        text = "Next steps take about a minute: default launcher, three optional permissions, navigation style, appearance and home layout. Every step can be revisited in Andle Settings.",
    )
}

@Composable
private fun WelcomeCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String) {
    val scheme = MaterialTheme.colorScheme
    AndleCard(containerColor = scheme.surfaceContainerLow, contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon = icon, tint = scheme.primary, size = 42)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Text(text = text, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun LauncherStep(state: SetupUiState, viewModel: SetupViewModel) {
    val scheme = MaterialTheme.colorScheme
    val granted = state.permissions.isDefaultLauncher
    StepTitle(
        title = "Make Andle your home screen",
        subtitle = "Android asks which app should be your Home app. Choose Andle OS so the launcher starts when you press Home and can host real widgets.",
    )
    AndleCard(containerColor = if (granted) scheme.primaryContainer else scheme.surface) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon = AndleIcons.Grid, tint = if (granted) scheme.onPrimaryContainer else scheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (granted) "Andle OS is your default launcher" else "Andle OS isn't your default launcher yet",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (granted) scheme.onPrimaryContainer else scheme.onSurface,
                )
                Text(
                    text = if (granted) "You can continue." else "Tap the button below and pick Andle OS in the Android dialog.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (granted) scheme.onPrimaryContainer.copy(alpha = 0.85f) else scheme.onSurfaceVariant,
                )
            }
            if (granted) {
                AndleBadge(text = "Active", containerColor = scheme.primary, contentColor = scheme.onPrimary)
            }
        }
        if (!granted) {
            Spacer(Modifier.height(12.dp))
            AndlePillButton(
                text = "Set Andle OS as Home",
                onClick = viewModel::requestDefaultLauncher,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    AndleInfoNote(
        text = "If the dialog doesn't appear, open Android Settings → Apps → Default apps → Home app and choose Andle OS. You can switch back at any time; Andle never changes this setting silently.",
    )
}

@Composable
private fun PermissionStep(
    title: String,
    intro: String,
    cards: List<Pair<String, String>>,
    grantedTitle: String,
    pendingTitle: String,
    actionLabel: String,
    granted: Boolean,
    onAction: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
) {
    val scheme = MaterialTheme.colorScheme
    StepTitle(title = title, subtitle = intro)
    AndleCard(containerColor = if (granted) scheme.primaryContainer else scheme.surface) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon = icon, tint = if (granted) scheme.onPrimaryContainer else scheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (granted) grantedTitle else pendingTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (granted) scheme.onPrimaryContainer else scheme.onSurface,
                )
            }
            if (granted) {
                AndleBadge(text = "Granted", containerColor = scheme.primary, contentColor = scheme.onPrimary)
            }
        }
        if (!granted) {
            Spacer(Modifier.height(12.dp))
            AndlePillButton(text = actionLabel, onClick = onAction, modifier = Modifier.fillMaxWidth())
        }
    }
    cards.forEach { (cardTitle, cardText) ->
        AndleCard(containerColor = scheme.surfaceContainerLow, contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
            Text(text = cardTitle, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            Spacer(Modifier.height(2.dp))
            Text(text = cardText, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
    AndleInfoNote(text = "Andle can't grant this for you and never assumes it. Android shows its own permission screen; when you come back, the status above updates automatically.")
}

@Composable
private fun NavigationStep(state: SetupUiState, viewModel: SetupViewModel) {
    val threeButton = state.prefs.navigationMode == "THREE_BUTTON"
    StepTitle(
        title = "Choose your navigation style",
        subtitle = "Both options keep Android's system navigation intact outside the launcher.",
    )
    NavigationPreviewCard(threeButton = threeButton, modifier = Modifier.fillMaxWidth())
    AndleCard {
        AndleChoiceField(
            title = "Navigation",
            options = listOf("Andle gestures", "Andle three-button"),
            selectedIndex = if (threeButton) 1 else 0,
            onSelect = { viewModel.setNavigationMode(if (it == 0) "GESTURES" else "THREE_BUTTON") },
        )
    }
    AndleInfoNote(
        text = "Gestures: Android's own gesture navigation stays active (swipe up for Home, swipe up and hold for Recents, edge swipe to go Back).\n\nThree-button: Andle draws its own Back, Home and Recents bar on the Home screen, with original shapes. Android doesn't let a third-party launcher replace the system navigation bar or system Recents, so Andle doesn't claim to.",
    )
}

@Composable
private fun AppearanceStep(state: SetupUiState, viewModel: SetupViewModel) {
    val prefs = state.prefs
    val themeMode = ThemeMode.fromKey(prefs.themeMode)
    StepTitle(
        title = "Pick your appearance",
        subtitle = "Start with one of these looks — every color and font can be changed later.",
    )
    ThemePreviewCard(
        paletteId = prefs.accentId,
        themeMode = themeMode,
        fontId = prefs.fontId,
        transparency = prefs.transparency,
        modifier = Modifier.fillMaxWidth(),
    )
    AndleCard {
        AndleChoiceField(
            title = "Theme mode",
            options = listOf("Automatic", "Light", "Dark"),
            selectedIndex = when (themeMode) {
                ThemeMode.SYSTEM -> 0
                ThemeMode.LIGHT -> 1
                ThemeMode.DARK -> 2
            },
            onSelect = {
                viewModel.setThemeMode(
                    when (it) {
                        0 -> ThemeMode.SYSTEM
                        1 -> ThemeMode.LIGHT
                        else -> ThemeMode.DARK
                    },
                )
            },
        )
        Text(text = "Palette", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        AndlePalettes.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { palette ->
                    AndleFilterChip(
                        text = palette.name,
                        selected = prefs.accentId == palette.id,
                        onClick = { viewModel.setAccent(palette.id) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HomeConfigStep(state: SetupUiState, viewModel: SetupViewModel) {
    val prefs = state.prefs
    val scheme = MaterialTheme.colorScheme
    StepTitle(
        title = "Tune your home screen",
        subtitle = "Set icon size, grid and dock. Everything here can be changed again in Settings.",
    )
    HomeGridPreviewCard(prefs = prefs, modifier = Modifier.fillMaxWidth())
    AndleCard {
        AndleSliderRow(
            title = "Icon size",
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
        )
        AndleSwitchRow(
            title = "Show app labels",
            checked = prefs.showIconLabels,
            onCheckedChange = viewModel::setShowIconLabels,
        )
    }
    AndleCard {
        Text(
            text = "Dock shortcuts",
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onSurface,
        )
        Text(
            text = "${state.dock.size} of 6 selected. Tap apps to pin or unpin them.",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(max = 230.dp).verticalScroll(rememberScrollState()),
        ) {
            state.apps.take(24).forEach { app ->
                val selected = app.appKey in state.dock
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { viewModel.toggleDockApp(app) }
                        .padding(vertical = 7.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (selected) scheme.primary else scheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = app.label.take(1).uppercase(),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) scheme.onPrimary else scheme.onSecondaryContainer,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        imageVector = if (selected) Icons.Rounded.Check else Icons.Rounded.Add,
                        contentDescription = if (selected) "Remove ${app.label} from dock" else "Add ${app.label} to dock",
                        tint = if (selected) scheme.primary else scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun CompletionStep(state: SetupUiState) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(12.dp))
        AndleLogo(size = 96.dp, paletteId = state.prefs.accentId)
        Spacer(Modifier.height(10.dp))
        Text(
            text = "You're all set",
            style = MaterialTheme.typography.headlineLarge,
            color = scheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "Andle OS is ready to use. You can revisit any setup step from Settings → Setup assistant.",
            style = MaterialTheme.typography.bodyLarge,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
    AndleCard {
        SummaryRow(
            label = "Default launcher",
            value = if (state.permissions.isDefaultLauncher) "Andle OS" else "Not set yet",
            ok = state.permissions.isDefaultLauncher,
        )
        SummaryRow(
            label = "Notification access",
            value = if (state.permissions.hasNotificationAccess) "Granted" else "Skipped",
            ok = state.permissions.hasNotificationAccess,
        )
        SummaryRow(
            label = "Overlay access (Side Dock)",
            value = if (state.permissions.hasOverlay) "Granted" else "Skipped",
            ok = state.permissions.hasOverlay,
        )
        SummaryRow(
            label = "Usage access (suggestions)",
            value = if (state.permissions.hasUsageAccess) "Granted" else "Skipped",
            ok = state.permissions.hasUsageAccess,
        )
        SummaryRow(
            label = "Navigation",
            value = if (state.prefs.navigationMode == "THREE_BUTTON") "Andle three-button" else "Andle gestures",
            ok = true,
        )
        SummaryRow(
            label = "Appearance",
            value = "${state.prefs.accentId.substringBefore(':').replaceFirstChar { it.uppercase() }} · ${state.prefs.themeMode.lowercase().replaceFirstChar { it.uppercase() }}",
            ok = true,
        )
    }
    AndleInfoNote(
        text = "Skipped permissions only affect their own features — the launcher works without them. You can grant them later in Andle Settings → Privacy & Permissions.",
    )
}

@Composable
private fun SummaryRow(label: String, value: String, ok: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (ok) Icons.Rounded.Check else Icons.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = if (ok) scheme.primary else scheme.outline,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = if (ok) scheme.primary else scheme.onSurfaceVariant,
        )
    }
}
