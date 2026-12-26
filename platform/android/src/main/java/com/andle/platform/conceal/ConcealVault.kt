package com.andle.platform.conceal

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.andle.core.common.conceal.ConcealMethod
import com.andle.core.common.conceal.VaultCrypto
import com.andle.core.common.conceal.VaultSecretRules
import com.andle.core.common.conceal.VaultVerifyResult
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

enum class ConcealItemKind(val key: String, val label: String) {
    PICTURES("pictures", "Pictures"),
    AUDIO("audio", "Audio"),
    VIDEOS("videos", "Videos"),
    DOCUMENTS("documents", "Documents"),
    OTHER("other", "Other");

    companion object {
        fun fromKey(key: String): ConcealItemKind = entries.firstOrNull { it.key == key } ?: OTHER

        fun classify(mime: String, name: String): ConcealItemKind {
            val m = mime.lowercase()
            val n = name.lowercase()
            return when {
                m.startsWith("image/") -> PICTURES
                m.startsWith("audio/") -> AUDIO
                m.startsWith("video/") -> VIDEOS
                m.startsWith("text/") || m.contains("pdf") || m.contains("word") || m.contains("document") ||
                    m.contains("sheet") || m.contains("presentation") || m.contains("json") || m.contains("xml") ||
                    n.endsWith(".txt") || n.endsWith(".pdf") || n.endsWith(".doc") || n.endsWith(".docx") ||
                    n.endsWith(".xls") || n.endsWith(".xlsx") || n.endsWith(".csv") || n.endsWith(".md") -> DOCUMENTS
                else -> OTHER
            }
        }
    }
}

data class ConcealItem(
    val id: String,
    val name: String,
    val mime: String,
    val kind: ConcealItemKind,
    val size: Long,
    val addedAt: Long,
)

/**
 * Conceal's encrypted private vault.
 *
 * Files are sealed with AES-256-GCM under a random 256-bit master key. The master key itself is
 * never stored in the clear: it is wrapped once with a key derived from the user's PIN/pattern
 * and once with a key derived from their recovery answer. Changing the PIN or the recovery
 * question only re-wraps the master key, so existing files stay readable. No PIN, pattern,
 * recovery answer or master key is ever written in plaintext.
 */
@Singleton
class ConcealVault @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val vaultDir = File(appContext.filesDir, "conceal/vault").apply { mkdirs() }
    private val indexFile = File(appContext.filesDir, "conceal/index.enc")
    private val photoDir = File(appContext.filesDir, "conceal/intruder").apply { mkdirs() }
    private val previewDir = File(appContext.cacheDir, "conceal_preview").apply { mkdirs() }

    @Volatile
    private var sessionKey: ByteArray? = null

    // ------------------------------------------------------------------ status

    val isConfigured: Boolean get() = prefs.contains(KEY_VERIFIER) && prefs.contains(KEY_WRAPPED_PIN)
    val method: ConcealMethod get() = ConcealMethod.fromKey(prefs.getString(KEY_METHOD, ConcealMethod.PIN.name).orEmpty())
    val recoveryQuestion: String get() = prefs.getString(KEY_RECOVERY_QUESTION, "").orEmpty()
    val failedAttempts: Int get() = prefs.getInt(KEY_FAILED, 0)
    val recoveryRequired: Boolean get() = failedAttempts >= MAX_ATTEMPTS
    val intruderEnabled: Boolean get() = prefs.getBoolean(KEY_INTRUDER, false)
    val unlocked: Boolean get() = sessionKey != null
    val recoveryLockRemainingMillis: Long
        get() = (prefs.getLong(KEY_RECOVERY_LOCK_UNTIL, 0L) - System.currentTimeMillis()).coerceAtLeast(0L)

    // ------------------------------------------------------------------ first-time setup

    fun setup(method: ConcealMethod, secret: String, question: String, answer: String): Boolean {
        if (isConfigured) return false
        if (!VaultSecretRules.isValidSecret(method, secret)) return false
        if (question.isBlank() || answer.isBlank()) return false
        val master = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }

        val pinSalt = VaultCrypto.newSalt()
        val pinKey = VaultCrypto.deriveKey(secret, pinSalt)
        val recoverySalt = VaultCrypto.newSalt()
        val recoveryKey = VaultCrypto.deriveKey(normaliseAnswer(answer), recoverySalt)

        prefs.edit()
            .putString(KEY_METHOD, method.name)
            .putString(KEY_PIN_SALT, pinSalt.toHex())
            .putString(KEY_VERIFIER, VaultCrypto.verifier(pinKey))
            .putString(KEY_WRAPPED_PIN, VaultCrypto.seal(master, pinKey).base64())
            .putString(KEY_RECOVERY_QUESTION, question)
            .putString(KEY_RECOVERY_SALT, recoverySalt.toHex())
            .putString(KEY_RECOVERY_VERIFIER, VaultCrypto.verifier(recoveryKey))
            .putString(KEY_WRAPPED_RECOVERY, VaultCrypto.seal(master, recoveryKey).base64())
            .putInt(KEY_FAILED, 0)
            .putLong(KEY_RECOVERY_LOCK_UNTIL, 0L)
            .apply()

        VaultCrypto.clear(pinKey)
        VaultCrypto.clear(recoveryKey)
        sessionKey = master
        writeIndex(emptyList())
        return true
    }

    // ------------------------------------------------------------------ authentication

    fun unlock(secret: String): VaultVerifyResult {
        if (!isConfigured) return VaultVerifyResult.Incorrect(0, false)
        val lockRemaining = recoveryLockRemainingMillis
        if (lockRemaining > 0L) return VaultVerifyResult.LockedOut(lockRemaining)
        if (recoveryRequired) return VaultVerifyResult.RecoveryRequired(failedAttempts)

        val salt = prefs.getString(KEY_PIN_SALT, "").orEmpty().hexToBytes()
        val expected = prefs.getString(KEY_VERIFIER, "").orEmpty()
        val key = VaultCrypto.deriveKey(secret, salt)
        if (expected.isNotEmpty() && VaultCrypto.matches(key, expected)) {
            val master = runCatching {
                VaultCrypto.open(prefs.getString(KEY_WRAPPED_PIN, "").orEmpty().unBase64(), key)
            }.getOrNull()
            VaultCrypto.clear(key)
            if (master == null) return VaultVerifyResult.Incorrect(failedAttempts, recoveryRequired)
            sessionKey = master
            prefs.edit().putInt(KEY_FAILED, 0).apply()
            return VaultVerifyResult.Success
        }
        VaultCrypto.clear(key)
        val attempts = failedAttempts + 1
        prefs.edit().putInt(KEY_FAILED, attempts).apply()
        return VaultVerifyResult.Incorrect(attempts, attempts >= MAX_ATTEMPTS)
    }

    /**
     * Checks the recovery answer. Correct answers clear the failed-attempt counter and unlock a
     * recovery session that may change the authentication method; the vault content itself still
     * requires normal authentication. Wrong answers are throttled with an expanding lockout and
     * the caller only ever learns true or false.
     */
    fun verifyRecovery(answer: String): Boolean {
        if (!isConfigured) return false
        if (recoveryLockRemainingMillis > 0L) return false
        val salt = prefs.getString(KEY_RECOVERY_SALT, "").orEmpty().hexToBytes()
        val expected = prefs.getString(KEY_RECOVERY_VERIFIER, "").orEmpty()
        val candidate = VaultCrypto.deriveKey(normaliseAnswer(answer), salt)
        val ok = expected.isNotEmpty() && VaultCrypto.matches(candidate, expected)
        VaultCrypto.clear(candidate)
        if (ok) {
            prefs.edit().putInt(KEY_FAILED, 0).putLong(KEY_RECOVERY_LOCK_UNTIL, 0L).apply()
        } else {
            val failures = prefs.getInt(KEY_RECOVERY_FAILURES, 0) + 1
            val lockMillis = (RECOVERY_THROTTLE_MILLIS * failures.coerceAtMost(6)).toLong()
            prefs.edit()
                .putInt(KEY_RECOVERY_FAILURES, failures)
                .putLong(KEY_RECOVERY_LOCK_UNTIL, System.currentTimeMillis() + lockMillis)
                .apply()
        }
        return ok
    }

    /**
     * Called after a correct recovery answer: unwraps the master key with the recovery key and
     * wraps it again with the new PIN or pattern. The vault content is never re-encrypted because
     * the master key does not change.
     */
    fun setSecretAfterRecovery(method: ConcealMethod, secret: String, recoveryAnswer: String): Boolean {
        if (!isConfigured) return false
        if (!VaultSecretRules.isValidSecret(method, secret)) return false
        if (recoveryLockRemainingMillis > 0L) return false
        val recoverySalt = prefs.getString(KEY_RECOVERY_SALT, "").orEmpty().hexToBytes()
        val recoveryKey = VaultCrypto.deriveKey(normaliseAnswer(recoveryAnswer), recoverySalt)
        val expected = prefs.getString(KEY_RECOVERY_VERIFIER, "").orEmpty()
        if (expected.isEmpty() || !VaultCrypto.matches(recoveryKey, expected)) {
            VaultCrypto.clear(recoveryKey)
            return false
        }
        val master = runCatching {
            VaultCrypto.open(prefs.getString(KEY_WRAPPED_RECOVERY, "").orEmpty().unBase64(), recoveryKey)
        }.getOrNull()
        VaultCrypto.clear(recoveryKey)
        if (master == null) return false
        val pinSalt = VaultCrypto.newSalt()
        val pinKey = VaultCrypto.deriveKey(secret, pinSalt)
        prefs.edit()
            .putString(KEY_METHOD, method.name)
            .putString(KEY_PIN_SALT, pinSalt.toHex())
            .putString(KEY_VERIFIER, VaultCrypto.verifier(pinKey))
            .putString(KEY_WRAPPED_PIN, VaultCrypto.seal(master, pinKey).base64())
            .putInt(KEY_FAILED, 0)
            .apply()
        VaultCrypto.clear(pinKey)
        VaultCrypto.clear(master)
        return true
    }

    /** Changes the PIN/pattern from inside an unlocked vault. */
    fun changeSecret(method: ConcealMethod, secret: String): Boolean {
        val master = sessionKey ?: return false
        if (!VaultSecretRules.isValidSecret(method, secret)) return false
        val pinSalt = VaultCrypto.newSalt()
        val pinKey = VaultCrypto.deriveKey(secret, pinSalt)
        prefs.edit()
            .putString(KEY_METHOD, method.name)
            .putString(KEY_PIN_SALT, pinSalt.toHex())
            .putString(KEY_VERIFIER, VaultCrypto.verifier(pinKey))
            .putString(KEY_WRAPPED_PIN, VaultCrypto.seal(master, pinKey).base64())
            .putInt(KEY_FAILED, 0)
            .apply()
        VaultCrypto.clear(pinKey)
        return true
    }

    fun changeRecovery(question: String, answer: String): Boolean {
        val master = sessionKey ?: return false
        if (question.isBlank() || answer.isBlank()) return false
        val salt = VaultCrypto.newSalt()
        val key = VaultCrypto.deriveKey(normaliseAnswer(answer), salt)
        prefs.edit()
            .putString(KEY_RECOVERY_QUESTION, question)
            .putString(KEY_RECOVERY_SALT, salt.toHex())
            .putString(KEY_RECOVERY_VERIFIER, VaultCrypto.verifier(key))
            .putString(KEY_WRAPPED_RECOVERY, VaultCrypto.seal(master, key).base64())
            .apply()
        VaultCrypto.clear(key)
        return true
    }

    fun verifyCurrentSecret(secret: String): Boolean {
        val master = sessionKey ?: return false
        val salt = prefs.getString(KEY_PIN_SALT, "").orEmpty().hexToBytes()
        val key = VaultCrypto.deriveKey(secret, salt)
        val ok = VaultCrypto.matches(key, prefs.getString(KEY_VERIFIER, "").orEmpty())
        VaultCrypto.clear(key)
        return ok && master.isNotEmpty()
    }

    fun lock() {
        sessionKey?.let { VaultCrypto.clear(it) }
        sessionKey = null
        clearPreviews()
    }

    // ------------------------------------------------------------------ content

    fun items(): List<ConcealItem> = readIndex().sortedByDescending { it.addedAt }

    fun itemsOf(kind: ConcealItemKind): List<ConcealItem> = items().filter { it.kind == kind }

    fun importUri(uri: Uri): ConcealItem? {
        val key = sessionKey ?: return null
        val resolver = appContext.contentResolver
        var name = "file"
        var mime = "application/octet-stream"
        runCatching {
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && cursor.moveToFirst()) name = cursor.getString(nameIndex) ?: name
            }
        }
        runCatching { resolver.getType(uri)?.let { mime = it } }
        val input = runCatching { resolver.openInputStream(uri) }.getOrNull() ?: return null
        return input.use { stream -> importStream(stream, name, mime, key) }
    }

    private fun importStream(input: InputStream, name: String, mime: String, key: ByteArray): ConcealItem? {
        val id = UUID.randomUUID().toString().replace("-", "")
        val dest = File(vaultDir, "$id.bin")
        val iv = VaultCrypto.newIv()
        var size = 0L
        val written = runCatching {
            FileOutputStream(dest).use { out ->
                out.write(iv)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(
                    Cipher.ENCRYPT_MODE,
                    SecretKeySpec(key, "AES"),
                    GCMParameterSpec(VaultCrypto.GCM_TAG_BITS, iv),
                )
                CipherOutputStream(out, cipher).use { sealed ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        sealed.write(buffer, 0, read)
                        size += read
                    }
                }
            }
            true
        }.getOrDefault(false)
        if (!written) {
            dest.delete()
            return null
        }
        val item = ConcealItem(
            id = id,
            name = name,
            mime = mime,
            kind = ConcealItemKind.classify(mime, name),
            size = size,
            addedAt = System.currentTimeMillis(),
        )
        val updated = items() + item
        if (!writeIndex(updated)) {
            dest.delete()
            return null
        }
        return item
    }

    fun exportTo(itemId: String, output: OutputStream): Boolean {
        val key = sessionKey ?: return false
        val file = File(vaultDir, "$itemId.bin")
        if (!file.exists()) return false
        return runCatching {
            openDecryptedStream(file, key).use { input -> input.copyTo(output) }
            true
        }.getOrDefault(false)
    }

    fun decryptToPreview(itemId: String): File? {
        val key = sessionKey ?: return null
        val item = items().firstOrNull { it.id == itemId } ?: return null
        val file = File(vaultDir, "$itemId.bin")
        if (!file.exists()) return null
        val extension = item.name.substringAfterLast('.', "").takeIf { it.length in 1..5 } ?: "bin"
        val preview = File(previewDir, "$itemId.$extension")
        return runCatching {
            FileOutputStream(preview).use { out -> openDecryptedStream(file, key).use { it.copyTo(out) } }
            preview
        }.getOrNull()
    }

    fun delete(itemId: String): Boolean {
        val key = sessionKey ?: return false
        if (key.isEmpty()) return false
        val updated = items().filterNot { it.id == itemId }
        writeIndex(updated)
        File(vaultDir, "$itemId.bin").delete()
        previewDir.listFiles()?.filter { it.name.startsWith("$itemId.") }?.forEach { it.delete() }
        return true
    }

    fun clearPreviews() {
        runCatching { previewDir.listFiles()?.forEach { it.delete() } }
    }

    /** Removes every concealed file (used when the user asks for it from settings). */
    fun wipe() {
        runCatching { vaultDir.listFiles()?.forEach { it.delete() } }
        runCatching { indexFile.delete() }
        lock()
    }

    private fun openDecryptedStream(file: File, key: ByteArray): InputStream {
        val input = FileInputStream(file)
        val iv = ByteArray(VaultCrypto.IV_BYTES)
        var read = 0
        while (read < iv.size) {
            val got = input.read(iv, read, iv.size - read)
            if (got <= 0) {
                input.close()
                throw java.io.IOException("Vault file is truncated")
            }
            read += got
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(VaultCrypto.GCM_TAG_BITS, iv),
        )
        return CipherInputStream(input, cipher)
    }

    // ------------------------------------------------------------------ index

    private fun readIndex(): List<ConcealItem> {
        val key = sessionKey ?: return emptyList()
        if (!indexFile.exists()) return emptyList()
        val plain = runCatching { VaultCrypto.open(indexFile.readBytes(), key) }.getOrNull() ?: return emptyList()
        return runCatching {
            val array = JSONArray(String(plain, Charsets.UTF_8))
            (0 until array.length()).mapNotNull { index ->
                val obj = array.optJSONObject(index) ?: return@mapNotNull null
                ConcealItem(
                    id = obj.optString("id"),
                    name = obj.optString("name"),
                    mime = obj.optString("mime"),
                    kind = ConcealItemKind.fromKey(obj.optString("kind")),
                    size = obj.optLong("size"),
                    addedAt = obj.optLong("addedAt"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun writeIndex(items: List<ConcealItem>): Boolean {
        val key = sessionKey ?: return false
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("name", item.name)
                    .put("mime", item.mime)
                    .put("kind", item.kind.key)
                    .put("size", item.size)
                    .put("addedAt", item.addedAt),
            )
        }
        return runCatching {
            indexFile.parentFile?.mkdirs()
            indexFile.writeBytes(VaultCrypto.seal(array.toString().toByteArray(Charsets.UTF_8), key))
            true
        }.getOrDefault(false)
    }

    // ------------------------------------------------------------------ intruder selfies

    fun setIntruderEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_INTRUDER, enabled).apply()
    }

    /**
     * Stores an intruder selfie inside Conceal. Photos are sealed with an Android Keystore key so
     * they stay private even before the vault PIN is entered; they are only shown in the unlocked
     * vault settings.
     */
    fun saveIntruderPhoto(jpeg: ByteArray): Boolean {
        if (jpeg.isEmpty()) return false
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, intruderKey())
            val sealed = cipher.iv + cipher.doFinal(jpeg)
            File(photoDir, "selfie-${System.currentTimeMillis()}.bin").writeBytes(sealed)
            // Keep the newest 20 selfies.
            photoDir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(MAX_INTRUDER_PHOTOS)?.forEach { it.delete() }
            true
        }.getOrDefault(false)
    }

    fun intruderPhotoFiles(): List<File> =
        photoDir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()

    fun decryptIntruderPhoto(file: File): ByteArray? = runCatching {
        val sealed = file.readBytes()
        if (sealed.size <= VaultCrypto.IV_BYTES) return null
        val iv = sealed.copyOfRange(0, VaultCrypto.IV_BYTES)
        val body = sealed.copyOfRange(VaultCrypto.IV_BYTES, sealed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, intruderKey(), GCMParameterSpec(VaultCrypto.GCM_TAG_BITS, iv))
        cipher.doFinal(body)
    }.getOrNull()

    fun deleteIntruderPhoto(file: File) {
        runCatching { file.delete() }
    }

    private fun intruderKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS_INTRUDER, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS_INTRUDER,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    // ------------------------------------------------------------------ helpers

    private fun normaliseAnswer(answer: String): String = answer.trim().lowercase()

    private fun ByteArray.toHex(): String = joinToString("") { byte ->
        val value = byte.toInt() and 0xFF
        (if (value < 16) "0" else "") + value.toString(16)
    }

    private fun String.hexToBytes(): ByteArray {
        if (length % 2 != 0) return ByteArray(0)
        return ByteArray(length / 2) { index ->
            substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }

    private fun ByteArray.base64(): String = Base64.encodeToString(this, Base64.NO_WRAP)

    private fun String.unBase64(): ByteArray = Base64.decode(this, Base64.NO_WRAP)

    companion object {
        const val MAX_ATTEMPTS = 5
        const val INTRUDER_AFTER_ATTEMPTS = 3
        const val RECOVERY_THROTTLE_MILLIS = 20_000L
        private const val MAX_INTRUDER_PHOTOS = 20
        private const val PREFS = "andle_conceal"
        private const val KEY_METHOD = "method"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_VERIFIER = "pin_verifier"
        private const val KEY_WRAPPED_PIN = "wrapped_pin"
        private const val KEY_RECOVERY_QUESTION = "recovery_question"
        private const val KEY_RECOVERY_SALT = "recovery_salt"
        private const val KEY_RECOVERY_VERIFIER = "recovery_verifier"
        private const val KEY_WRAPPED_RECOVERY = "wrapped_recovery"
        private const val KEY_FAILED = "failed_attempts"
        private const val KEY_RECOVERY_FAILURES = "recovery_failures"
        private const val KEY_RECOVERY_LOCK_UNTIL = "recovery_lock_until"
        private const val KEY_INTRUDER = "intruder_enabled"
        private const val KEY_ALIAS_INTRUDER = "andle_conceal_intruder"
    }
}
