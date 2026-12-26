package com.andle.core.common.conceal

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Conceal's cryptography. Nothing reversible is ever stored: only a salted PBKDF2 key and a
 * one-way verifier derived from that key. Files are sealed with AES-256-GCM using the derived
 * key, so the PIN (or pattern) is required to read them back.
 *
 * Written against plain JCA so the same code runs on Android and in fast JVM unit tests.
 */
data class VaultSealed(val iv: ByteArray, val cipherText: ByteArray)

object VaultCrypto {
    const val ITERATIONS = 120_000
    const val KEY_BITS = 256
    const val GCM_TAG_BITS = 128
    const val IV_BYTES = 12
    const val SALT_BYTES = 16
    private const val VERIFIER_LABEL = "andle-conceal-verifier-v1"
    private val random = SecureRandom()

    fun newSalt(): ByteArray = ByteArray(SALT_BYTES).also { random.nextBytes(it) }

    fun newIv(): ByteArray = ByteArray(IV_BYTES).also { random.nextBytes(it) }

    /** PBKDF2-HMAC-SHA256. The returned array is the AES-256 key. */
    fun deriveKey(secret: String, salt: ByteArray, iterations: Int = ITERATIONS): ByteArray {
        val spec = PBEKeySpec(secret.toCharArray(), salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /**
     * One-way verifier stored alongside the vault configuration. It is derived from the key,
     * so it can check a secret but cannot be turned back into the key.
     */
    fun verifier(key: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(key)
        digest.update(VERIFIER_LABEL.toByteArray(Charsets.UTF_8))
        return digest.digest().toHex()
    }

    fun matches(key: ByteArray, expectedVerifier: String): Boolean {
        val actual = verifier(key).toByteArray(Charsets.UTF_8)
        val expected = expectedVerifier.lowercase().toByteArray(Charsets.UTF_8)
        return actual.size == expected.size && MessageDigest.isEqual(actual, expected)
    }

    fun encrypt(plain: ByteArray, key: ByteArray): VaultSealed {
        val iv = newIv()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        return VaultSealed(iv = iv, cipherText = cipher.doFinal(plain))
    }

    fun decrypt(sealed: VaultSealed, key: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, sealed.iv))
        return cipher.doFinal(sealed.cipherText)
    }

    /** Self-contained container: [IV_BYTES] IV followed by the GCM ciphertext and tag. */
    fun seal(plain: ByteArray, key: ByteArray): ByteArray {
        val sealed = encrypt(plain, key)
        return sealed.iv + sealed.cipherText
    }

    fun open(container: ByteArray, key: ByteArray): ByteArray {
        require(container.size > IV_BYTES) { "Sealed data is too short" }
        return decrypt(
            VaultSealed(
                iv = container.copyOfRange(0, IV_BYTES),
                cipherText = container.copyOfRange(IV_BYTES, container.size),
            ),
            key,
        )
    }

    fun clear(bytes: ByteArray) {
        bytes.fill(0)
    }

    private fun ByteArray.toHex(): String {
        val out = StringBuilder(size * 2)
        forEach { byte ->
            val value = byte.toInt() and 0xFF
            out.append(HEX[value ushr 4]).append(HEX[value and 0x0F])
        }
        return out.toString()
    }

    private const val HEX = "0123456789abcdef"
}

/** Validation shared by the PIN and pattern screens. */
object VaultSecretRules {
    const val MIN_PIN_LENGTH = 4
    const val MAX_PIN_LENGTH = 8
    const val MIN_PATTERN_NODES = 4

    fun isValidPin(pin: String): Boolean =
        pin.length in MIN_PIN_LENGTH..MAX_PIN_LENGTH && pin.all { it in '0'..'9' }

    /** A pattern is stored as the visited 3x3 node numbers in order, e.g. "1235789". */
    fun isValidPattern(nodes: String): Boolean =
        nodes.length >= MIN_PATTERN_NODES && nodes.all { it in '1'..'9' } && nodes.toSet().size == nodes.length

    fun isValidSecret(method: ConcealMethod, secret: String): Boolean = when (method) {
        ConcealMethod.PIN -> isValidPin(secret)
        ConcealMethod.PATTERN -> isValidPattern(secret)
    }
}

enum class ConcealMethod { PIN, PATTERN;
    companion object {
        fun fromKey(key: String): ConcealMethod = entries.firstOrNull { it.name == key } ?: PIN
    }
}

/** What a verification attempt returned. The UI never learns more than this. */
sealed class VaultVerifyResult {
    data object Success : VaultVerifyResult()
    data class Incorrect(val failedAttempts: Int, val recoveryRequired: Boolean) : VaultVerifyResult()
    data class LockedOut(val retryAfterMillis: Long) : VaultVerifyResult()
    data class RecoveryRequired(val failedAttempts: Int) : VaultVerifyResult()
}
