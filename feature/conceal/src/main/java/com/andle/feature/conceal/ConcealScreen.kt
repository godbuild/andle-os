package com.andle.feature.conceal

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andle.core.common.conceal.ConcealMethod
import com.andle.core.common.conceal.VaultSecretRules
import com.andle.core.designsystem.components.AndleCard
import com.andle.core.designsystem.components.AndleFilterChip
import com.andle.core.designsystem.components.AndleInfoNote
import com.andle.core.designsystem.components.AndlePillButton
import com.andle.core.designsystem.components.AndleSwitchRow
import com.andle.core.designsystem.components.AndleTopBar
import com.andle.platform.conceal.ConcealItemKind
import kotlinx.coroutines.delay
import kotlin.math.hypot

/**
 * Conceal — Andle's encrypted private vault.
 *
 * Opened from Gesture & Navigation → Conceal (after device authentication) or with a two-finger
 * upward swipe on the Home screen. Nothing inside is readable without the PIN/pattern: files are
 * AES-256-GCM sealed in app-private storage and the metadata index is encrypted too.
 */
@Composable
fun ConcealScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ConcealViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val item = state.preview
        if (uri != null && item != null) viewModel.exportItem(item, uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        viewModel.importUris(uris)
    }

    BackHandler(enabled = true) {
        when (state.stage) {
            ConcealStage.UNLOCKED -> {
                if (state.preview != null) viewModel.closePreview() else viewModel.lockNow()
            }
            ConcealStage.SETTINGS -> {
                if (state.viewingIntruderPhoto != null) viewModel.closeIntruderPhoto() else viewModel.backFromSettings()
            }
            ConcealStage.CHANGE_SECRET, ConcealStage.CONFIRM_NEW_SECRET, ConcealStage.CHANGE_RECOVERY -> viewModel.backFromSettings()
            ConcealStage.RECOVERY_NEW_SECRET -> viewModel.lockNow()
            ConcealStage.INTRO, ConcealStage.SETUP_SECRET, ConcealStage.CONFIRM_SECRET, ConcealStage.SETUP_RECOVERY -> onClose()
            else -> onClose()
        }
    }

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            AndleTopBar(
                title = "Conceal",
                onBack = {
                    when (state.stage) {
                        ConcealStage.UNLOCKED -> viewModel.lockNow()
                        ConcealStage.SETTINGS -> viewModel.backFromSettings()
                        else -> onClose()
                    }
                },
            )
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (state.stage) {
                    ConcealStage.DEVICE_AUTH -> DeviceAuthGate(
                        hasDeviceLock = (context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.isDeviceSecure == true,
                        onAuthResult = viewModel::onDeviceAuthResult,
                        onContinueWithoutLock = viewModel::continueWithoutDeviceLock,
                    )
                    ConcealStage.INTRO -> ConcealIntro(onStart = viewModel::startSetup, onClose = onClose)
                    ConcealStage.SETUP_SECRET -> SecretEntryScreen(
                        title = "Create your ${if (state.method == ConcealMethod.PIN) "PIN" else "pattern"}",
                        subtitle = "You'll use this to unlock Conceal. It is never stored — only a key derived from it is kept.",
                        method = state.method,
                        value = state.secretEntry,
                        onValueChange = viewModel::onSecretChanged,
                        onMethodChange = viewModel::setMethod,
                        onSubmit = viewModel::submitSecret,
                        message = state.message,
                        showMethodPicker = true,
                    )
                    ConcealStage.CONFIRM_SECRET -> SecretEntryScreen(
                        title = "Confirm your ${if (state.method == ConcealMethod.PIN) "PIN" else "pattern"}",
                        subtitle = "Enter it once more.",
                        method = state.method,
                        value = state.secretEntry,
                        onValueChange = viewModel::onSecretChanged,
                        onSubmit = viewModel::submitSecret,
                        message = state.message,
                    )
                    ConcealStage.SETUP_RECOVERY -> RecoverySetupScreen(
                        message = state.message,
                        onConfirm = viewModel::completeSetup,
                    )
                    ConcealStage.LOCKED -> SecretEntryScreen(
                        title = "Unlock Conceal",
                        subtitle = if (state.failedAttempts > 0) {
                            "Incorrect. ${(5 - state.failedAttempts).coerceAtLeast(0)} attempts left before your recovery question."
                        } else {
                            "Enter your ${if (state.method == ConcealMethod.PIN) "PIN" else "pattern"} to reveal concealed content."
                        },
                        method = state.method,
                        value = state.secretEntry,
                        onValueChange = viewModel::onSecretChanged,
                        onSubmit = viewModel::submitSecret,
                        message = state.message,
                    )
                    ConcealStage.RECOVERY -> RecoveryAnswerScreen(
                        question = state.recoveryQuestion,
                        message = state.message,
                        lockOutMillis = state.recoveryLockRemainingMillis,
                        onSubmit = viewModel::submitRecoveryAnswer,
                    )
                    ConcealStage.RECOVERY_NEW_SECRET -> SecretEntryScreen(
                        title = "Choose a new ${if (state.method == ConcealMethod.PIN) "PIN" else "pattern"}",
                        subtitle = "Your answer was verified. Concealed files stay exactly as they are.",
                        method = state.method,
                        value = state.secretEntry,
                        onValueChange = viewModel::onSecretChanged,
                        onMethodChange = viewModel::setMethod,
                        onSubmit = viewModel::submitSecret,
                        message = state.message,
                        showMethodPicker = true,
                    )
                    ConcealStage.UNLOCKED -> VaultContent(
                        state = state,
                        onCategoryChange = viewModel::setCategory,
                        onImport = { importLauncher.launch(arrayOf("*/*")) },
                        onPreview = viewModel::previewItem,
                        onDelete = viewModel::deleteItem,
                        onSettings = viewModel::openSettings,
                        onLock = viewModel::lockNow,
                        onClosePreview = viewModel::closePreview,
                        onExportPreview = { exportLauncher.launch(state.preview?.name ?: "conceal-export") },
                    )
                    ConcealStage.SETTINGS -> SettingsContent(
                        state = state,
                        onChangeSecret = viewModel::beginChangeSecret,
                        onChangeRecovery = viewModel::beginChangeRecovery,
                        onIntruderToggle = viewModel::setIntruderEnabled,
                        onViewPhoto = viewModel::viewIntruderPhoto,
                        onDeletePhoto = viewModel::deleteIntruderPhoto,
                        onClosePhoto = viewModel::closeIntruderPhoto,
                        onLock = viewModel::lockNow,
                    )
                    ConcealStage.CHANGE_SECRET -> SecretEntryScreen(
                        title = "Change ${if (state.method == ConcealMethod.PIN) "PIN" else "pattern"}",
                        subtitle = "Choose your new unlock secret.",
                        method = state.method,
                        value = state.secretEntry,
                        onValueChange = viewModel::onSecretChanged,
                        onMethodChange = viewModel::setMethod,
                        onSubmit = viewModel::submitChangeSecret,
                        message = state.message,
                        showMethodPicker = true,
                    )
                    ConcealStage.CONFIRM_NEW_SECRET -> SecretEntryScreen(
                        title = "Confirm the new ${if (state.method == ConcealMethod.PIN) "PIN" else "pattern"}",
                        subtitle = "Enter it again.",
                        method = state.method,
                        value = state.secretEntry,
                        onValueChange = viewModel::onSecretChanged,
                        onSubmit = viewModel::submitChangeSecret,
                        message = state.message,
                    )
                    ConcealStage.CHANGE_RECOVERY -> RecoveryChangeScreen(
                        currentQuestion = state.recoveryQuestion,
                        message = state.message,
                        onSave = viewModel::changeRecovery,
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ device authentication

@Composable
private fun DeviceAuthGate(
    hasDeviceLock: Boolean,
    onAuthResult: (Boolean) -> Unit,
    onContinueWithoutLock: () -> Unit,
) {
    val context = LocalContext.current
    var prompted by remember { mutableStateOf(false) }
    val confirmLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        onAuthResult(result.resultCode == android.app.Activity.RESULT_OK)
    }

    LaunchedEffect(Unit) {
        if (prompted) return@LaunchedEffect
        prompted = true
        if (!hasDeviceLock) {
            // No lock screen is configured: continue to Conceal's own PIN/pattern setup.
            onContinueWithoutLock()
            return@LaunchedEffect
        }
        val activity = context as? FragmentActivity
        val canBiometric = BiometricManager.from(context)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL) ==
            BiometricManager.BIOMETRIC_SUCCESS
        if (activity != null && canBiometric) {
            val prompt = BiometricPrompt(
                activity,
                androidx.core.content.ContextCompat.getMainExecutor(context),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        onAuthResult(true)
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        onAuthResult(false)
                    }
                },
            )
            prompt.authenticate(
                BiometricPrompt.PromptInfo.Builder()
                    .setTitle("Unlock Andle OS")
                    .setSubtitle("Confirm it's you to set up Conceal")
                    .setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
                    )
                    .build(),
            )
        } else {
            val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            val intent: Intent? = keyguard?.createConfirmDeviceCredentialIntent(
                "Unlock Andle OS",
                "Confirm it's you to set up Conceal",
            )
            if (intent != null) {
                confirmLauncher.launch(intent)
            } else {
                onContinueWithoutLock()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Confirm it's you",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Conceal asks for your device biometric or screen lock before it is set up or changed.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp),
            )
            if (!hasDeviceLock) {
                Spacer(Modifier.height(16.dp))
                AndlePillButton(text = "Continue", onClick = onContinueWithoutLock)
            }
        }
    }
}

// ------------------------------------------------------------------ intro

@Composable
private fun ConcealIntro(onStart: () -> Unit, onClose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        VaultIllustration(modifier = Modifier.fillMaxWidth().height(220.dp))
        Spacer(Modifier.height(12.dp))
        Text(
            text = "A private vault only you can open",
            style = MaterialTheme.typography.headlineSmall,
            color = scheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Conceal stores pictures, audio, videos, documents and other files encrypted on this device. " +
                "They never appear in the app library, suggestions or anywhere else in Andle OS.",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        AndleCard(containerColor = scheme.surfaceContainerLow) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IllustrationBadge("1")
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "On the Home screen, swipe up with two fingers to open Conceal.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IllustrationBadge("2")
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "Enter your PIN or pattern. Five wrong attempts ask your recovery question.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IllustrationBadge("3")
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "Add files with the import button. Everything is encrypted with AES-256-GCM.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        AndlePillButton(
            text = "Set up Conceal",
            onClick = onStart,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onClose) {
            Text(text = "Not now", color = scheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun IllustrationBadge(text: String) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.size(28.dp).clip(CircleShape).background(scheme.primary.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = scheme.primary)
    }
}

@Composable
private fun VaultIllustration(modifier: Modifier = Modifier) {
    val palette = com.andle.core.designsystem.theme.AndleTheme.colors.palette
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(30.dp))
            .background(Brush.linearGradient(listOf(palette.navy, palette.primary, palette.lightBlue))),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(122.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.28f))
                .border(2.dp, Color.White.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(52.dp),
            )
        }
        Text(
            text = "CONCEAL",
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
        )
        Box(modifier = Modifier.align(Alignment.Center).size(0.dp))
    }
}

// ------------------------------------------------------------------ secret entry (PIN / pattern)

@Composable
private fun SecretEntryScreen(
    title: String,
    subtitle: String,
    method: ConcealMethod,
    value: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    message: String?,
    onMethodChange: ((ConcealMethod) -> Unit)? = null,
    showMethodPicker: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val valid = VaultSecretRules.isValidSecret(method, value)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = scheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp),
        )
        if (showMethodPicker && onMethodChange != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AndleFilterChip(
                    text = "Numeric PIN",
                    selected = method == ConcealMethod.PIN,
                    onClick = { onMethodChange(ConcealMethod.PIN) },
                    modifier = Modifier.weight(1f),
                )
                AndleFilterChip(
                    text = "Pattern",
                    selected = method == ConcealMethod.PATTERN,
                    onClick = { onMethodChange(ConcealMethod.PATTERN) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        message?.let { text ->
            Spacer(Modifier.height(10.dp))
            AndleInfoNote(text = text, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(16.dp))

        if (method == ConcealMethod.PIN) {
            PinDots(length = value.length, modifier = Modifier.padding(vertical = 8.dp))
            PinKeypad(
                onDigit = { digit -> if (value.length < VaultSecretRules.MAX_PIN_LENGTH) onValueChange(value + digit) },
                onBackspace = { if (value.isNotEmpty()) onValueChange(value.dropLast(1)) },
                onClear = { onValueChange("") },
            )
        } else {
            PatternGrid(
                value = value,
                onChange = onValueChange,
                modifier = Modifier.padding(vertical = 10.dp),
            )
            Text(
                text = "${value.length} of at least ${VaultSecretRules.MIN_PATTERN_NODES} dots connected",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            TextButton(onClick = { onValueChange("") }) {
                Text(text = "Reset pattern", color = scheme.primary)
            }
        }

        Spacer(Modifier.height(12.dp))
        AndlePillButton(
            text = "Continue",
            onClick = onSubmit,
            enabled = valid,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PinDots(length: Int, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(VaultSecretRules.MAX_PIN_LENGTH) { index ->
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(if (index < length) scheme.primary else scheme.surfaceContainerHighest)
                    .border(1.dp, scheme.outlineVariant, CircleShape),
            )
        }
    }
}

@Composable
private fun PinKeypad(
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(listOf('1', '2', '3'), listOf('4', '5', '6'), listOf('7', '8', '9')).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                row.forEach { digit -> KeypadKey(label = digit.toString()) { onDigit(digit) } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            KeypadKey(label = "Clear", wide = true, textSize = true, onClick = onClear)
            KeypadKey(label = "0") { onDigit('0') }
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(scheme.surfaceContainerHigh)
                    .clickable { onBackspace() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Delete last digit", tint = scheme.onSurface)
            }
        }
    }
}

@Composable
private fun KeypadKey(label: String, wide: Boolean = false, textSize: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .then(if (wide) Modifier.width(158.dp).height(72.dp) else Modifier.size(72.dp))
            .clip(CircleShape)
            .background(scheme.surfaceContainerHigh)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = if (textSize) MaterialTheme.typography.labelLarge else MaterialTheme.typography.headlineSmall,
            color = scheme.onSurface,
        )
    }
}

/** 3x3 pattern grid: drag across dots to connect them. Nodes are stored as "1".."9". */
@Composable
private fun PatternGrid(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val dotColor = scheme.outlineVariant
    val selectedColor = scheme.primary
    val lineColor = scheme.primary
    val latestValue = rememberUpdatedState(value)
    val latestOnChange = rememberUpdatedState(onChange)

    Canvas(
        modifier = modifier
            .fillMaxWidth(0.82f)
            .aspectRatio(1f)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { position ->
                        val hit = patternNodeAt(position, size.width.toFloat(), size.height.toFloat())
                        latestOnChange.value(if (hit != null) hit.toString() else "")
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val hit = patternNodeAt(change.position, size.width.toFloat(), size.height.toFloat())
                        val current = latestValue.value
                        if (hit != null && !current.contains(hit.toString())) {
                            latestOnChange.value(current + hit.toString())
                        }
                    },
                    onDragEnd = { },
                    onDragCancel = { },
                )
            },
    ) {
        val cell = this.size.width / 3f
        val radius = cell * 0.13f
        val selected = value.mapNotNull { it.digitToIntOrNull() }
        // Connector lines
        for (index in 0 until selected.size - 1) {
            val a = selected[index] - 1
            val b = selected[index + 1] - 1
            val start = Offset((a % 3 + 0.5f) * cell, (a / 3 + 0.5f) * cell)
            val end = Offset((b % 3 + 0.5f) * cell, (b / 3 + 0.5f) * cell)
            drawLine(color = lineColor.copy(alpha = 0.65f), start = start, end = end, strokeWidth = cell * 0.07f, cap = StrokeCap.Round)
        }
        for (node in 1..9) {
            val col = (node - 1) % 3
            val row = (node - 1) / 3
            val center = Offset((col + 0.5f) * cell, (row + 0.5f) * cell)
            val isSelected = node in selected
            if (isSelected) {
                drawCircle(color = selectedColor.copy(alpha = 0.25f), radius = radius * 2f, center = center)
            }
            drawCircle(color = if (isSelected) selectedColor else dotColor, radius = radius, center = center)
        }
    }
}

private fun patternNodeAt(position: Offset, width: Float, height: Float): Int? {
    if (width <= 0f || height <= 0f) return null
    val cellW = width / 3f
    val cellH = height / 3f
    val hitRadius = minOf(cellW, cellH) * 0.34f
    for (node in 1..9) {
        val col = (node - 1) % 3
        val row = (node - 1) / 3
        val centerX = (col + 0.5f) * cellW
        val centerY = (row + 0.5f) * cellH
        if (hypot((position.x - centerX).toDouble(), (position.y - centerY).toDouble()) <= hitRadius) return node
    }
    return null
}

// ------------------------------------------------------------------ recovery setup / answer

private val RECOVERY_QUESTIONS = listOf(
    "What was the name of your first pet?",
    "In which city were you born?",
    "What is your favourite food?",
    "What was your first phone model?",
    "Who is your favourite teacher?",
)

@Composable
private fun RecoverySetupScreen(message: String?, onConfirm: (String, String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var question by remember { mutableStateOf(RECOVERY_QUESTIONS.first()) }
    var customQuestion by remember { mutableStateOf("") }
    var useCustom by remember { mutableStateOf(false) }
    var answer by remember { mutableStateOf("") }
    val finalQuestion = if (useCustom) customQuestion.trim() else question
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Text(text = "Recovery question", style = MaterialTheme.typography.headlineSmall, color = scheme.onBackground)
        Text(
            text = "If you forget your PIN or pattern, this question is the only way back in. The answer is stored hashed, never in plaintext.",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        message?.let {
            Spacer(Modifier.height(10.dp))
            AndleInfoNote(text = it)
        }
        Spacer(Modifier.height(14.dp))
        RECOVERY_QUESTIONS.forEach { option ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (!useCustom && question == option) scheme.primary.copy(alpha = 0.14f) else scheme.surfaceContainerLow)
                    .clickable { question = option; useCustom = false }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(if (!useCustom && question == option) scheme.primary else scheme.outlineVariant),
                )
                Spacer(Modifier.width(12.dp))
                Text(text = option, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (useCustom) scheme.primary.copy(alpha = 0.14f) else scheme.surfaceContainerLow)
                .clickable { useCustom = true }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(if (useCustom) scheme.primary else scheme.outlineVariant),
            )
            Spacer(Modifier.width(12.dp))
            Text(text = "Write my own question", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
        }
        if (useCustom) {
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = customQuestion,
                onValueChange = { customQuestion = it.take(120) },
                label = { Text("Your question") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = answer,
            onValueChange = { answer = it.take(80) },
            label = { Text("Answer") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        AndlePillButton(
            text = "Finish setup",
            onClick = { onConfirm(finalQuestion, answer) },
            enabled = finalQuestion.isNotBlank() && answer.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun RecoveryAnswerScreen(
    question: String,
    message: String?,
    lockOutMillis: Long,
    onSubmit: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var answer by remember { mutableStateOf("") }
    var remaining by remember(lockOutMillis) { mutableStateOf(lockOutMillis) }
    LaunchedEffect(lockOutMillis) {
        remaining = lockOutMillis
        while (remaining > 0L) {
            delay(1000)
            remaining = (remaining - 1000).coerceAtLeast(0)
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Text(text = "Recovery", style = MaterialTheme.typography.headlineSmall, color = scheme.onBackground)
        Spacer(Modifier.height(8.dp))
        Text(
            text = question.ifBlank { "No recovery question is configured." },
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onSurface,
        )
        message?.let {
            Spacer(Modifier.height(10.dp))
            AndleInfoNote(text = it)
        }
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = answer,
            onValueChange = { answer = it.take(80) },
            label = { Text("Your answer") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(14.dp))
        AndlePillButton(
            text = if (remaining > 0L) "Wait ${(remaining / 1000) + 1}s" else "Verify answer",
            onClick = { onSubmit(answer) },
            enabled = answer.isNotBlank() && remaining <= 0L,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun RecoveryChangeScreen(
    currentQuestion: String,
    message: String?,
    onSave: (String, String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var question by remember { mutableStateOf(currentQuestion.ifBlank { RECOVERY_QUESTIONS.first() }) }
    var answer by remember { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Text(text = "Recovery question", style = MaterialTheme.typography.headlineSmall, color = scheme.onBackground)
        message?.let {
            Spacer(Modifier.height(10.dp))
            AndleInfoNote(text = it)
        }
        Spacer(Modifier.height(14.dp))
        RECOVERY_QUESTIONS.forEach { option ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (question == option) scheme.primary.copy(alpha = 0.14f) else scheme.surfaceContainerLow)
                    .clickable { question = option }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Text(text = option, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = question,
            onValueChange = { question = it.take(120) },
            label = { Text("Question") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = answer,
            onValueChange = { answer = it.take(80) },
            label = { Text("New answer") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(14.dp))
        AndlePillButton(
            text = "Save recovery question",
            onClick = { onSave(question, answer) },
            enabled = question.isNotBlank() && answer.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(24.dp))
    }
}

// ------------------------------------------------------------------ vault content

@Composable
private fun VaultContent(
    state: ConcealUiState,
    onCategoryChange: (ConcealItemKind) -> Unit,
    onImport: () -> Unit,
    onPreview: (com.andle.platform.conceal.ConcealItem) -> Unit,
    onDelete: (com.andle.platform.conceal.ConcealItem) -> Unit,
    onSettings: () -> Unit,
    onLock: () -> Unit,
    onClosePreview: () -> Unit,
    onExportPreview: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val kinds = ConcealItemKind.entries
    val pagerState = rememberPagerState(initialPage = kinds.indexOf(state.activeCategory).coerceAtLeast(0), pageCount = { kinds.size })

    LaunchedEffect(pagerState.currentPage) {
        val kind = kinds.getOrNull(pagerState.currentPage)
        if (kind != null && kind != state.activeCategory) onCategoryChange(kind)
    }
    LaunchedEffect(state.activeCategory) {
        val index = kinds.indexOf(state.activeCategory)
        if (index >= 0 && pagerState.currentPage != index) pagerState.animateScrollToPage(index)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "${state.items.size} ${if (state.items.size == 1) "item" else "items"} · ${formatBytes(state.items.sumOf { it.size })}",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            AndlePillButton(text = "Add files", onClick = onImport, icon = Icons.Rounded.Add)
            Spacer(Modifier.width(6.dp))
            IconButton(onClick = onSettings) {
                Icon(Icons.Rounded.Settings, contentDescription = "Conceal settings", tint = scheme.onSurface)
            }
            IconButton(onClick = onLock) {
                Icon(Icons.Rounded.Lock, contentDescription = "Lock Conceal", tint = scheme.onSurface)
            }
        }
        state.message?.let { text ->
            AndleInfoNote(text = text, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            kinds.forEachIndexed { index, kind ->
                val count = state.items.count { it.kind == kind }
                AndleFilterChip(
                    text = if (count > 0) "${kind.label} $count" else kind.label,
                    selected = pagerState.currentPage == index,
                    onClick = { onCategoryChange(kind) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            pageSpacing = 12.dp,
        ) { page ->
            val kind = kinds.getOrNull(page) ?: return@HorizontalPager
            val items = state.items.filter { it.kind == kind }
            if (items.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "No ${kind.label.lowercase()} yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = "Files you add are encrypted and only visible here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(items, key = { it.id }) { item ->
                        VaultItemCard(
                            item = item,
                            onOpen = { onPreview(item) },
                            onDelete = { onDelete(item) },
                        )
                    }
                }
            }
        }
    }

    state.preview?.let { item ->
        PreviewDialog(
            item = item,
            bitmap = state.previewBitmap,
            previewFile = state.previewFile,
            onDismiss = onClosePreview,
            onExport = onExportPreview,
        )
    }
}

@Composable
private fun VaultItemCard(
    item: com.andle.platform.conceal.ConcealItem,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(scheme.surfaceContainerLow)
            .clickable { onOpen() }
            .padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(scheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = item.name.substringAfterLast('.', "").take(4).uppercase().ifBlank { "FILE" },
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.primary,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete ${item.name}", tint = scheme.error, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.name,
            style = MaterialTheme.typography.titleSmall,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "${item.kind.label} · ${formatBytes(item.size)}",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PreviewDialog(
    item: com.andle.platform.conceal.ConcealItem,
    bitmap: Bitmap?,
    previewFile: java.io.File?,
    onDismiss: () -> Unit,
    onExport: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                when {
                    bitmap != null -> Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = item.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp).clip(RoundedCornerShape(16.dp)),
                    )
                    previewFile != null -> Text(
                        text = when (item.kind) {
                            ConcealItemKind.AUDIO, ConcealItemKind.VIDEOS ->
                                "Decrypted for preview inside Conceal only. This format plays best in its own player after exporting it to a chosen folder."
                            ConcealItemKind.DOCUMENTS ->
                                "Decrypted document preview isn't available inside Conceal. Export it to a folder you choose to read it."
                            else -> "This file type can't be previewed here. You can export it to a folder you choose."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                    else -> Text(
                        text = "Couldn't decrypt this file on this device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.error,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "${item.kind.label} · ${formatBytes(item.size)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onExport) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

// ------------------------------------------------------------------ settings

@Composable
private fun SettingsContent(
    state: ConcealUiState,
    onChangeSecret: () -> Unit,
    onChangeRecovery: () -> Unit,
    onIntruderToggle: (Boolean) -> Unit,
    onViewPhoto: (java.io.File) -> Unit,
    onDeletePhoto: (java.io.File) -> Unit,
    onClosePhoto: () -> Unit,
    onLock: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onIntruderToggle(true)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        state.message?.let { AndleInfoNote(text = it) }

        AndleCard {
            Text(text = "Authentication", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            Text(
                text = "Your vault is protected by a ${if (state.method == ConcealMethod.PIN) "numeric PIN" else "pattern"}. Changing it re-wraps the vault key; your files stay intact.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            AndlePillButton(text = "Change PIN or pattern", onClick = onChangeSecret, filled = false)
        }

        AndleCard {
            Text(text = "Recovery question", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            Text(
                text = state.recoveryQuestion.ifBlank { "Not set" },
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
                modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(10.dp))
            AndlePillButton(text = "Change recovery question", onClick = onChangeRecovery, filled = false)
        }

        AndleCard {
            AndleSwitchRow(
                title = "Intruder selfie",
                subtitle = "After 3 wrong attempts, Conceal tries to take a front-camera photo while this screen is open. Photos are encrypted and only visible here.",
                checked = state.intruderEnabled,
                onCheckedChange = { enabled ->
                    if (enabled) {
                        if (state.cameraPermissionGranted) {
                            onIntruderToggle(true)
                        } else {
                            cameraLauncher.launch(Manifest.permission.CAMERA)
                        }
                    } else {
                        onIntruderToggle(false)
                    }
                },
                icon = Icons.Rounded.Lock,
            )
            if (state.intruderPhotos.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "${state.intruderPhotos.size} captured ${if (state.intruderPhotos.size == 1) "photo" else "photos"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                state.intruderPhotos.take(6).forEachIndexed { index, file ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Attempt photo ${index + 1}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { onViewPhoto(file) }) { Text("View") }
                        IconButton(onClick = { onDeletePhoto(file) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete photo", tint = scheme.error)
                        }
                    }
                }
            }
        }

        AndlePillButton(text = "Lock Conceal now", onClick = onLock, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(24.dp))
    }

    state.viewingIntruderPhoto?.let { bitmap ->
        AlertDialog(
            onDismissRequest = onClosePhoto,
            title = { Text("Intruder photo") },
            text = {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Captured intruder photo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).clip(RoundedCornerShape(16.dp)),
                )
            },
            confirmButton = { TextButton(onClick = onClosePhoto) { Text("Close") } },
        )
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> String.format(java.util.Locale.US, "%.1f GB", bytes / 1_000_000_000.0)
    bytes >= 1_000_000 -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000 -> String.format(java.util.Locale.US, "%.0f KB", bytes / 1_000.0)
    else -> "$bytes B"
}
