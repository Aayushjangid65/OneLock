package com.example.core

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

/**
 * Handles cryptographic PIN hashing (PBKDF2 with random salt), constant-time verification,
 * optional AndroidKeyStore AES-GCM wrapping, and escalating wrong-PIN cooldown logic.
 */
object PinSecurityManager {
    const val MIN_PIN_LENGTH = 4
    const val MAX_PIN_LENGTH = 12

    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "aj_lock_pin_wrapper_v1"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12

    private val secureRandom = SecureRandom()

    data class PinHashRecord(
        val saltBase64: String,
        val hashBase64: String,
        val iterations: Int,
        val algorithm: String
    )

    data class CooldownDecision(
        val failedAttempts: Int,
        val cooldownDurationMs: Long
    )

    fun isValidPinFormat(pin: String): Boolean {
        return pin.length in MIN_PIN_LENGTH..MAX_PIN_LENGTH && pin.all { it in '0'..'9' }
    }

    fun hashPin(pin: String): PinHashRecord {
        require(isValidPinFormat(pin)) { "PIN must be $MIN_PIN_LENGTH–$MAX_PIN_LENGTH digits." }
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        val algorithm = resolvePbkdf2Algorithm()
        val hash = deriveKey(pin.toCharArray(), salt, ITERATIONS, algorithm)
        return PinHashRecord(
            saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP),
            hashBase64 = Base64.encodeToString(hash, Base64.NO_WRAP),
            iterations = ITERATIONS,
            algorithm = algorithm
        )
    }

    fun verifyPin(pin: String, record: PinHashRecord): Boolean {
        if (!isValidPinFormat(pin)) return false
        return runCatching {
            val salt = Base64.decode(record.saltBase64, Base64.NO_WRAP)
            val expectedHash = Base64.decode(record.hashBase64, Base64.NO_WRAP)
            val candidateHash = deriveKey(pin.toCharArray(), salt, record.iterations, record.algorithm)
            val match = MessageDigest.isEqual(expectedHash, candidateHash)
            candidateHash.fill(0)
            match
        }.getOrDefault(false)
    }

    /**
     * Computes escalating short cooldowns after repeated wrong PIN attempts.
     */
    fun computeCooldownAfterFailure(previousFailures: Int): CooldownDecision {
        val next = previousFailures + 1
        val durationMs = when {
            next >= 10 -> 120_000L
            next >= 8 -> 60_000L
            next >= 5 -> 30_000L
            else -> 0L
        }
        return CooldownDecision(failedAttempts = next, cooldownDurationMs = durationMs)
    }

    fun remainingAttemptsBeforeCooldown(failedAttempts: Int): Int {
        return when {
            failedAttempts < 5 -> 5 - failedAttempts
            failedAttempts < 8 -> 8 - failedAttempts
            failedAttempts < 10 -> 10 - failedAttempts
            else -> 1
        }
    }

    fun encryptWithKeystore(plainText: String): String? {
        return runCatching {
            val secretKey = getOrCreateKeystoreKey() ?: return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + cipherBytes.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrNull()
    }

    fun decryptWithKeystore(encoded: String): String? {
        return runCatching {
            val secretKey = getOrCreateKeystoreKey() ?: return null
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= GCM_IV_BYTES) return null
            val iv = combined.copyOfRange(0, GCM_IV_BYTES)
            val cipherBytes = combined.copyOfRange(GCM_IV_BYTES, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrNull()
    }

    private fun resolvePbkdf2Algorithm(): String {
        return runCatching {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            "PBKDF2WithHmacSHA256"
        }.getOrDefault("PBKDF2WithHmacSHA1")
    }

    private fun deriveKey(
        chars: CharArray,
        salt: ByteArray,
        iterations: Int,
        algorithm: String
    ): ByteArray {
        val spec = PBEKeySpec(chars, salt, iterations, KEY_LENGTH_BITS)
        try {
            val factory = SecretKeyFactory.getInstance(algorithm)
            return factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    private fun getOrCreateKeystoreKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }
}
