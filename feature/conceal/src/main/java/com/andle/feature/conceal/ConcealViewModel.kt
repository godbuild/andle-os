package com.andle.feature.conceal

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.andle.core.common.conceal.ConcealMethod
import com.andle.core.common.conceal.VaultSecretRules
import com.andle.core.common.conceal.VaultVerifyResult
import com.andle.platform.conceal.ConcealItem
import com.andle.platform.conceal.ConcealItemKind
import com.andle.platform.conceal.ConcealVault
import com.andle.platform.conceal.IntruderSelfieCapture
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

enum class ConcealStage {
    DEVICE_AUTH,
    INTRO,
    SETUP_SECRET,
    CONFIRM_SECRET,
    SETUP_RECOVERY,
    LOCKED,
    RECOVERY,
    RECOVERY_NEW_SECRET,
    UNLOCKED,
    SETTINGS,
    CHANGE_SECRET,
    CONFIRM_NEW_SECRET,
    CHANGE_RECOVERY,
}

data class ConcealUiState(
    val stage: ConcealStage = ConcealStage.DEVICE_AUTH,
    val method: ConcealMethod = ConcealMethod.PIN,
    val secretEntry: String = "",
    val pendingFirstSecret: String = "",
    val failedAttempts: Int = 0,
    val recoveryRequired: Boolean = false,
    val lockOutRemainingMillis: Long = 0L,
    val recoveryQuestion: String = "",
    val recoveryLockRemainingMillis: Long = 0L,
    val message: String? = null,
    val items: List<ConcealItem> = emptyList(),
    val activeCategory: ConcealItemKind = ConcealItemKind.PICTURES,
    val intruderEnabled: Boolean = false,
    val intruderPhotos: List<File> = emptyList(),
    val viewingIntruderPhoto: Bitmap? = null,
    val preview: ConcealItem? = null,
    val previewFile: File? = null,
    val previewBitmap: Bitmap? = null,
    val busy: Boolean = false,
    val cameraPermissionGranted: Boolean = false,
    val deviceSecure: Boolean = true,
)

@HiltViewModel
class ConcealViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val vault: ConcealVault,
) : ViewModel() {

    private val _state = MutableStateFlow(
        ConcealUiState(
            stage = if (vault.isConfigured) ConcealStage.LOCKED else ConcealStage.DEVICE_AUTH,
            method = vault.method,
            failedAttempts = vault.failedAttempts,
            recoveryRequired = vault.recoveryRequired,
            recoveryQuestion = vault.recoveryQuestion,
            intruderEnabled = vault.intruderEnabled,
            cameraPermissionGranted = hasCameraPermission(),
        ),
    )
    val state: StateFlow<ConcealUiState> = _state.asStateFlow()

    private var recoveryAnswerForReset: String? = null
    private var pendingRecoveryQuestion: String = ""
    private var intruderCaptureAttempted = false

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    // ------------------------------------------------------------------ device authentication gate

    fun onDeviceAuthResult(success: Boolean) {
        _state.update { current ->
            when {
                !success -> current.copy(message = "Device authentication was cancelled. Conceal needs it before setup.")
                vault.isConfigured -> current.copy(stage = ConcealStage.LOCKED, message = null)
                else -> current.copy(stage = ConcealStage.INTRO, message = null)
            }
        }
    }

    /** Called when the device has no secure lock screen: Conceal still protects itself with its PIN. */
    fun continueWithoutDeviceLock() {
        _state.update { current ->
            if (vault.isConfigured) {
                current.copy(stage = ConcealStage.LOCKED)
            } else {
                current.copy(stage = ConcealStage.INTRO)
            }
        }
    }

    fun startSetup() {
        _state.update { it.copy(stage = ConcealStage.SETUP_SECRET, secretEntry = "", message = null) }
    }

    fun setMethod(method: ConcealMethod) {
        _state.update { it.copy(method = method, secretEntry = "", message = null) }
    }

    // ------------------------------------------------------------------ secret entry

    fun onSecretChanged(secret: String, isPattern: Boolean = false) {
        val method = _state.value.method
        val trimmed = if (isPattern) secret else secret.filter { it.isDigit() }.take(VaultSecretRules.MAX_PIN_LENGTH)
        _state.update { it.copy(secretEntry = trimmed) }
    }

    fun clearEntry() {
        _state.update { it.copy(secretEntry = "") }
    }

    fun submitSecret() {
        val current = _state.value
        val secret = current.secretEntry
        when (current.stage) {
            ConcealStage.SETUP_SECRET -> {
                if (!VaultSecretRules.isValidSecret(current.method, secret)) {
                    _state.update {
                        it.copy(
                            message = if (current.method == ConcealMethod.PIN) {
                                "Use 4 to 8 digits for your PIN."
                            } else {
                                "Connect at least 4 dots for your pattern."
                            },
                        )
                    }
                    return
                }
                _state.update {
                    it.copy(
                        pendingFirstSecret = secret,
                        secretEntry = "",
                        stage = ConcealStage.CONFIRM_SECRET,
                        message = "Enter the same ${if (current.method == ConcealMethod.PIN) "PIN" else "pattern"} again to confirm.",
                    )
                }
            }
            ConcealStage.CONFIRM_SECRET -> {
                if (secret != current.pendingFirstSecret) {
                    _state.update {
                        it.copy(secretEntry = "", message = "Those didn't match. Enter your ${if (current.method == ConcealMethod.PIN) "PIN" else "pattern"} again.")
                    }
                    return
                }
                _state.update {
                    it.copy(secretEntry = "", stage = ConcealStage.SETUP_RECOVERY, message = "Choose a recovery question and answer.")
                }
            }
            ConcealStage.LOCKED -> verifyUnlock(secret)
            ConcealStage.RECOVERY_NEW_SECRET -> {
                if (!VaultSecretRules.isValidSecret(current.method, secret)) {
                    _state.update {
                        it.copy(
                            message = if (current.method == ConcealMethod.PIN) {
                                "Use 4 to 8 digits for your new PIN."
                            } else {
                                "Connect at least 4 dots for your new pattern."
                            },
                        )
                    }
                    return
                }
                val answer = recoveryAnswerForReset ?: return
                viewModelScope.launch {
                    val ok = withContext(Dispatchers.IO) { vault.setSecretAfterRecovery(current.method, secret, answer) }
                    if (ok) {
                        recoveryAnswerForReset = null
                        _state.update {
                            it.copy(
                                stage = ConcealStage.LOCKED,
                                secretEntry = "",
                                failedAttempts = 0,
                                recoveryRequired = false,
                                message = "Your ${if (current.method == ConcealMethod.PIN) "PIN" else "pattern"} was changed. Unlock with your new one.",
                            )
                        }
                    } else {
                        _state.update { it.copy(secretEntry = "", message = "The new ${if (current.method == ConcealMethod.PIN) "PIN" else "pattern"} couldn't be saved.") }
                    }
                }
            }
            ConcealStage.UNLOCKED, ConcealStage.SETTINGS -> Unit
            else -> Unit
        }
    }

    private fun verifyUnlock(secret: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { vault.unlock(secret) }
            when (result) {
                is VaultVerifyResult.Success -> {
                    intruderCaptureAttempted = false
                    _state.update {
                        it.copy(
                            stage = ConcealStage.UNLOCKED,
                            secretEntry = "",
                            failedAttempts = 0,
                            recoveryRequired = false,
                            message = null,
                            lockOutRemainingMillis = 0L,
                        )
                    }
                    refreshContent()
                }
                is VaultVerifyResult.Incorrect -> {
                    _state.update {
                        it.copy(
                            secretEntry = "",
                            failedAttempts = result.failedAttempts,
                            recoveryRequired = result.recoveryRequired,
                        )
                    }
                    if (result.failedAttempts >= IntruderThreshold) {
                        maybeCaptureIntruder()
                    }
                    if (result.recoveryRequired) {
                        _state.update {
                            it.copy(
                                stage = ConcealStage.RECOVERY,
                                message = "Too many attempts. Answer your recovery question to continue.",
                            )
                        }
                    } else {
                        _state.update { it.copy(message = "Incorrect. Try again.") }
                    }
                }
                is VaultVerifyResult.LockedOut -> {
                    _state.update {
                        it.copy(
                            secretEntry = "",
                            message = "Too many attempts. Try again in ${(result.retryAfterMillis / 1000) + 1} seconds.",
                        )
                    }
                }
                is VaultVerifyResult.RecoveryRequired -> {
                    _state.update {
                        it.copy(
                            secretEntry = "",
                            failedAttempts = result.failedAttempts,
                            recoveryRequired = true,
                            stage = ConcealStage.RECOVERY,
                            message = "Too many attempts. Answer your recovery question to continue.",
                        )
                    }
                }
            }
        }
    }

    /** Attempts one intruder selfie per unlock screen after the third failed attempt. */
    private fun maybeCaptureIntruder() {
        if (intruderCaptureAttempted) return
        if (!vault.intruderEnabled || !hasCameraPermission()) return
        intruderCaptureAttempted = true
        val capture = IntruderSelfieCapture(context)
        if (!capture.isAvailable()) return
        capture.capture { jpeg ->
            if (jpeg != null) {
                viewModelScope.launch(Dispatchers.IO) { vault.saveIntruderPhoto(jpeg) }
            }
        }
    }

    // ------------------------------------------------------------------ recovery

    fun submitRecoveryAnswer(answer: String) {
        viewModelScope.launch {
            val remaining = vault.recoveryLockRemainingMillis
            if (remaining > 0L) {
                _state.update {
                    it.copy(
                        recoveryLockRemainingMillis = remaining,
                        message = "Please wait ${(remaining / 1000) + 1} seconds before trying again.",
                    )
                }
                return@launch
            }
            val ok = withContext(Dispatchers.IO) { vault.verifyRecovery(answer) }
            if (ok) {
                recoveryAnswerForReset = answer
                _state.update {
                    it.copy(
                        stage = ConcealStage.RECOVERY_NEW_SECRET,
                        secretEntry = "",
                        method = vault.method,
                        recoveryLockRemainingMillis = 0L,
                        message = "Answer verified. Choose a new ${if (vault.method == ConcealMethod.PIN) "PIN" else "pattern"}.",
                    )
                }
            } else {
                val lock = vault.recoveryLockRemainingMillis
                _state.update {
                    it.copy(
                        recoveryLockRemainingMillis = lock,
                        message = if (lock > 0L) {
                            "That answer isn't right. Try again in ${(lock / 1000) + 1} seconds."
                        } else {
                            "That answer isn't right."
                        },
                    )
                }
            }
        }
    }

    // ------------------------------------------------------------------ first-time configuration

    fun completeSetup(question: String, answer: String) {
        val current = _state.value
        if (question.isBlank() || answer.isBlank()) {
            _state.update { it.copy(message = "Enter a recovery question and an answer.") }
            return
        }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                vault.setup(current.method, current.pendingFirstSecret, question.trim(), answer.trim())
            }
            if (ok) {
                _state.update {
                    it.copy(
                        stage = ConcealStage.UNLOCKED,
                        secretEntry = "",
                        pendingFirstSecret = "",
                        recoveryQuestion = question.trim(),
                        message = "Conceal is ready. Swipe up with two fingers on the Home screen to open it.",
                    )
                }
                refreshContent()
            } else {
                _state.update { it.copy(message = "Conceal couldn't be configured. Try again.") }
            }
        }
    }

    // ------------------------------------------------------------------ vault content

    fun refreshContent() {
        viewModelScope.launch {
            val items = withContext(Dispatchers.IO) { vault.items() }
            val photos = withContext(Dispatchers.IO) { vault.intruderPhotoFiles() }
            _state.update { it.copy(items = items, intruderPhotos = photos, intruderEnabled = vault.intruderEnabled) }
        }
    }

    fun setCategory(kind: ConcealItemKind) {
        _state.update { it.copy(activeCategory = kind) }
    }

    fun importUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, message = null) }
            val imported = withContext(Dispatchers.IO) { uris.mapNotNull { uri -> vault.importUri(uri) } }
            _state.update {
                it.copy(
                    busy = false,
                    message = if (imported.isEmpty()) {
                        "Nothing was imported. Check the file and try again."
                    } else {
                        "Imported ${imported.size} ${if (imported.size == 1) "file" else "files"} into Conceal."
                    },
                )
            }
            refreshContent()
        }
    }

    fun exportItem(item: ConcealItem, uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { output -> vault.exportTo(item.id, output) } ?: false
            }
            _state.update { it.copy(message = if (ok) "Exported ${item.name}" else "Couldn't export ${item.name}") }
        }
    }

    fun deleteItem(item: ConcealItem) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { vault.delete(item.id) }
            if (_state.value.preview?.id == item.id) closePreview()
            _state.update { it.copy(message = "${item.name} deleted") }
            refreshContent()
        }
    }

    fun previewItem(item: ConcealItem) {
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) { vault.decryptToPreview(item.id) }
            val bitmap = if (item.kind == ConcealItemKind.PICTURES && file != null) {
                withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() }
            } else {
                null
            }
            _state.update { it.copy(preview = item, previewFile = file, previewBitmap = bitmap, message = null) }
        }
    }

    fun closePreview() {
        vault.clearPreviews()
        _state.update { it.copy(preview = null, previewFile = null, previewBitmap = null) }
    }

    // ------------------------------------------------------------------ settings

    fun openSettings() {
        _state.update { it.copy(stage = ConcealStage.SETTINGS, secretEntry = "", message = null) }
        refreshContent()
    }

    fun backFromSettings() {
        _state.update { it.copy(stage = if (vault.unlocked) ConcealStage.UNLOCKED else ConcealStage.LOCKED, message = null) }
    }

    fun beginChangeSecret() {
        _state.update { it.copy(stage = ConcealStage.CHANGE_SECRET, secretEntry = "", method = vault.method, message = "Choose a new ${if (vault.method == ConcealMethod.PIN) "PIN" else "pattern"}.") }
    }

    fun beginChangeRecovery() {
        _state.update { it.copy(stage = ConcealStage.CHANGE_RECOVERY, message = null) }
    }

    fun submitChangeSecret() {
        val current = _state.value
        val secret = current.secretEntry
        when (current.stage) {
            ConcealStage.CHANGE_SECRET -> {
                if (!VaultSecretRules.isValidSecret(current.method, secret)) {
                    _state.update {
                        it.copy(
                            message = if (current.method == ConcealMethod.PIN) "Use 4 to 8 digits." else "Connect at least 4 dots.",
                        )
                    }
                    return
                }
                _state.update {
                    it.copy(
                        pendingFirstSecret = secret,
                        secretEntry = "",
                        stage = ConcealStage.CONFIRM_NEW_SECRET,
                        message = "Enter it again to confirm.",
                    )
                }
            }
            ConcealStage.CONFIRM_NEW_SECRET -> {
                if (secret != current.pendingFirstSecret) {
                    _state.update { it.copy(secretEntry = "", message = "Those didn't match. Enter the new ${if (current.method == ConcealMethod.PIN) "PIN" else "pattern"} again.") }
                    return
                }
                viewModelScope.launch {
                    val ok = withContext(Dispatchers.IO) { vault.changeSecret(current.method, secret) }
                    _state.update {
                        if (ok) {
                            it.copy(
                                stage = ConcealStage.SETTINGS,
                                secretEntry = "",
                                pendingFirstSecret = "",
                                message = "Your ${if (current.method == ConcealMethod.PIN) "PIN" else "pattern"} was changed.",
                            )
                        } else {
                            it.copy(secretEntry = "", message = "The change couldn't be saved.")
                        }
                    }
                }
            }
            else -> Unit
        }
    }

    fun changeRecovery(question: String, answer: String) {
        if (question.isBlank() || answer.isBlank()) {
            _state.update { it.copy(message = "Enter a recovery question and an answer.") }
            return
        }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { vault.changeRecovery(question.trim(), answer.trim()) }
            _state.update {
                it.copy(
                    stage = ConcealStage.SETTINGS,
                    recoveryQuestion = question.trim(),
                    message = if (ok) "Recovery question updated." else "The recovery question couldn't be saved.",
                )
            }
        }
    }

    fun setIntruderEnabled(enabled: Boolean) {
        vault.setIntruderEnabled(enabled)
        _state.update { it.copy(intruderEnabled = enabled, message = if (enabled) "Intruder selfie is on. A photo is taken after 3 wrong attempts while this screen is open." else "Intruder selfie is off.") }
    }

    fun viewIntruderPhoto(file: File) {
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                vault.decryptIntruderPhoto(file)?.let { bytes -> BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
            }
            _state.update { it.copy(viewingIntruderPhoto = bitmap, message = if (bitmap == null) "That photo couldn't be opened." else null) }
        }
    }

    fun closeIntruderPhoto() {
        _state.update { it.copy(viewingIntruderPhoto = null) }
    }

    fun deleteIntruderPhoto(file: File) {
        vault.deleteIntruderPhoto(file)
        _state.update { it.copy(intruderPhotos = vault.intruderPhotoFiles()) }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }

    fun onCameraPermissionResult(granted: Boolean) {
        _state.update { it.copy(cameraPermissionGranted = granted, message = if (granted) "Camera access granted." else "Without camera access the intruder selfie can't be taken.") }
    }

    fun lockNow() {
        vault.lock()
        recoveryAnswerForReset = null
        _state.update {
            it.copy(
                stage = ConcealStage.LOCKED,
                items = emptyList(),
                preview = null,
                previewFile = null,
                previewBitmap = null,
                viewingIntruderPhoto = null,
                secretEntry = "",
                message = null,
                failedAttempts = vault.failedAttempts,
            )
        }
    }

    override fun onCleared() {
        vault.lock()
        super.onCleared()
    }

    private companion object {
        const val IntruderThreshold = 3
    }
}
