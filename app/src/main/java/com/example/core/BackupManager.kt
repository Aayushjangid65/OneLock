package com.example.core

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class RestoredBackupData(
    val exportedAtWallMs: Long,
    val lockedPackages: Set<String>,
    val perAppRelockTimings: Map<String, RelockTiming>,
    val schedules: List<LockSchedule>,
    val profiles: List<AppProfile>,
    val biometricEnabled: Boolean?,
    val strongBiometricOnlyEnabled: Boolean?,
    val relockTiming: RelockTiming?,
    val scrambledKeypadEnabled: Boolean?,
    val flipToLockEnabled: Boolean?,
    val shakeToLockEnabled: Boolean?,
    val unlockSongDurationSeconds: Int?,
    val unlockSongVolumePercent: Int?,
    val randomSongClipEnabled: Boolean?,
    val themeMode: ThemeMode?,
    val lockScreenStyle: LockScreenStyle?,
    val lockScreenMessage: String?,
    val keypadAlignment: KeypadAlignment?,
    val mindfulPauseEnabled: Boolean?,
    val lockOnChargingEnabled: Boolean?,
    val lockOnPowerSaveEnabled: Boolean?,
    val keypadHapticsEnabled: Boolean?,
    val showLockBatteryDateEnabled: Boolean?,
    val bigClockEnabled: Boolean?,
    val lockedFirstSortEnabled: Boolean?,
    val flagSecureEnabled: Boolean?,
    val hideAppNameOnLockScreenEnabled: Boolean?
)

sealed class BackupDecryptResult {
    data class Success(val data: RestoredBackupData) : BackupDecryptResult()
    data class Error(val message: String) : BackupDecryptResult()
}

/**
 * 100% offline passphrase-encrypted backup serializer using PBKDF2 + AES-256-GCM.
 * Never exports PIN hashes, salts, cooldowns, or wrong-attempt logs.
 */
object BackupManager {
    const val MIN_PASSPHRASE_LENGTH = 6
    const val MAX_BACKUP_BYTES = 2 * 1024 * 1024 // 2 MB cap
    private const val FORMAT_ID = "onelock-backup"
    private const val FORMAT_VERSION = 1
    private const val ITERATIONS = 120_000
    private const val MIN_ALLOWED_ITERATIONS = 10_000
    private const val MAX_ALLOWED_ITERATIONS = 500_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    private val secureRandom = SecureRandom()

    fun exportEncrypted(
        settings: AppSettings,
        profiles: List<AppProfile>,
        passphrase: String,
        selfPackageName: String,
        nowWallMs: Long = System.currentTimeMillis()
    ): ByteArray {
        require(passphrase.length >= MIN_PASSPHRASE_LENGTH) {
            "Passphrase must be at least $MIN_PASSPHRASE_LENGTH characters."
        }

        val payload = buildPayloadJson(settings, profiles, selfPackageName, nowWallMs)
            .toString()
            .toByteArray(Charsets.UTF_8)

        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val kdf = resolvePbkdf2Algorithm()
        val keyBytes = deriveKey(passphrase.toCharArray(), salt, ITERATIONS, kdf)

        val cipherBytes = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val secretKey = SecretKeySpec(keyBytes, "AES")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(payload)
        } finally {
            keyBytes.fill(0)
            payload.fill(0)
        }

        val envelope = JSONObject().apply {
            put("format", FORMAT_ID)
            put("version", FORMAT_VERSION)
            put("kdf", kdf)
            put("iterations", ITERATIONS)
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("ciphertext", Base64.encodeToString(cipherBytes, Base64.NO_WRAP))
        }
        return envelope.toString().toByteArray(Charsets.UTF_8)
    }

    fun importEncrypted(
        rawBytes: ByteArray,
        passphrase: String,
        selfPackageName: String
    ): BackupDecryptResult {
        if (rawBytes.isEmpty()) {
            return BackupDecryptResult.Error("Backup file is empty.")
        }
        if (rawBytes.size > MAX_BACKUP_BYTES) {
            return BackupDecryptResult.Error("Backup file is too large (max 2 MB).")
        }
        if (passphrase.isEmpty()) {
            return BackupDecryptResult.Error("Enter the backup passphrase.")
        }

        return runCatching {
            val envelope = JSONObject(String(rawBytes, Charsets.UTF_8))
            if (envelope.optString("format") != FORMAT_ID) {
                return BackupDecryptResult.Error("This file is not a OneLock backup.")
            }
            val version = envelope.optInt("version", -1)
            if (version != FORMAT_VERSION) {
                return BackupDecryptResult.Error("Unsupported backup version ($version).")
            }
            val kdf = envelope.optString("kdf", "PBKDF2WithHmacSHA256")
            if (kdf != "PBKDF2WithHmacSHA256" && kdf != "PBKDF2WithHmacSHA1") {
                return BackupDecryptResult.Error("Unsupported backup encryption format.")
            }
            val iterations = envelope.optInt("iterations", -1)
            if (iterations !in MIN_ALLOWED_ITERATIONS..MAX_ALLOWED_ITERATIONS) {
                return BackupDecryptResult.Error("Invalid backup encryption parameters.")
            }

            val salt = Base64.decode(envelope.getString("salt"), Base64.NO_WRAP)
            val iv = Base64.decode(envelope.getString("iv"), Base64.NO_WRAP)
            val cipherBytes = Base64.decode(envelope.getString("ciphertext"), Base64.NO_WRAP)
            if (salt.size != SALT_BYTES || iv.size != IV_BYTES || cipherBytes.isEmpty()) {
                return BackupDecryptResult.Error("Backup file looks corrupted.")
            }

            val keyBytes = deriveKey(passphrase.toCharArray(), salt, iterations, kdf)
            val plainBytes = try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                val secretKey = SecretKeySpec(keyBytes, "AES")
                cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                cipher.doFinal(cipherBytes)
            } finally {
                keyBytes.fill(0)
            }

            val payloadJson = try {
                JSONObject(String(plainBytes, Charsets.UTF_8))
            } finally {
                plainBytes.fill(0)
            }
            BackupDecryptResult.Success(parsePayloadJson(payloadJson, selfPackageName))
        }.getOrElse {
            BackupDecryptResult.Error("Wrong passphrase or corrupted backup file.")
        }
    }

    private fun buildPayloadJson(
        settings: AppSettings,
        profiles: List<AppProfile>,
        selfPackageName: String,
        nowWallMs: Long
    ): JSONObject {
        val lockedArray = JSONArray(
            settings.lockedPackages
                .filter { it.isNotBlank() && it != selfPackageName }
                .sorted()
        )
        val overridesObj = JSONObject().apply {
            settings.perAppRelockTimings.forEach { (pkg, timing) ->
                if (pkg.isNotBlank() && pkg != selfPackageName) {
                    put(pkg, timing.name)
                }
            }
        }
        val schedulesArray = JSONArray().apply {
            settings.schedules.take(LockStore.MAX_SCHEDULES).forEach { schedule ->
                put(schedule.toJsonObject())
            }
        }
        val profilesArray = JSONArray().apply {
            profiles.take(LockStore.MAX_PROFILES).forEach { profile ->
                put(
                    JSONObject().apply {
                        put("id", profile.id)
                        put("name", profile.name)
                        put(
                            "packages",
                            JSONArray(profile.packages.filter { it.isNotBlank() && it != selfPackageName }.sorted())
                        )
                    }
                )
            }
        }
        val prefsObj = JSONObject().apply {
            put("biometricEnabled", settings.biometricEnabled)
            put("strongBiometricOnlyEnabled", settings.strongBiometricOnlyEnabled)
            put("relockTiming", settings.relockTiming.name)
            put("scrambledKeypadEnabled", settings.scrambledKeypadEnabled)
            put("flipToLockEnabled", settings.flipToLockEnabled)
            put("shakeToLockEnabled", settings.shakeToLockEnabled)
            put("unlockSongDurationSeconds", settings.unlockSongDurationSeconds)
            put("unlockSongVolumePercent", settings.unlockSongVolumePercent)
            put("randomSongClipEnabled", settings.randomSongClipEnabled)
            put("themeMode", settings.themeMode.name)
            put("lockScreenStyle", settings.lockScreenStyle.name)
            put("lockScreenMessage", settings.lockScreenMessage.take(LockStore.MAX_LOCK_MESSAGE_LENGTH))
            put("keypadAlignment", settings.keypadAlignment.name)
            put("mindfulPauseEnabled", settings.mindfulPauseEnabled)
            put("lockOnChargingEnabled", settings.lockOnChargingEnabled)
            put("lockOnPowerSaveEnabled", settings.lockOnPowerSaveEnabled)
            put("keypadHapticsEnabled", settings.keypadHapticsEnabled)
            put("showLockBatteryDateEnabled", settings.showLockBatteryDateEnabled)
            put("bigClockEnabled", settings.bigClockEnabled)
            put("lockedFirstSortEnabled", settings.lockedFirstSortEnabled)
            put("flagSecureEnabled", settings.flagSecureEnabled)
            put("hideAppNameOnLockScreenEnabled", settings.hideAppNameOnLockScreenEnabled)
        }

        return JSONObject().apply {
            put("exportedAtWallMs", nowWallMs)
            put("lockedPackages", lockedArray)
            put("perAppRelockTimings", overridesObj)
            put("schedules", schedulesArray)
            put("profiles", profilesArray)
            put("settings", prefsObj)
        }
    }

    private fun parsePayloadJson(json: JSONObject, selfPackageName: String): RestoredBackupData {
        val lockedArray = json.optJSONArray("lockedPackages")
        val lockedPackages = buildSet {
            if (lockedArray != null) {
                for (i in 0 until lockedArray.length()) {
                    val pkg = lockedArray.optString(i, "").trim()
                    if (pkg.isNotEmpty() && pkg != selfPackageName) add(pkg)
                }
            }
        }

        val overridesObj = json.optJSONObject("perAppRelockTimings")
        val perAppRelockTimings = buildMap {
            if (overridesObj != null) {
                val keys = overridesObj.keys()
                while (keys.hasNext()) {
                    val pkg = keys.next().trim()
                    if (pkg.isEmpty() || pkg == selfPackageName) continue
                    val timingName = overridesObj.optString(pkg, "")
                    val timing = RelockTiming.entries.firstOrNull { it.name == timingName } ?: continue
                    put(pkg, timing)
                }
            }
        }

        val schedulesArray = json.optJSONArray("schedules")
        val schedules = buildList {
            if (schedulesArray != null) {
                val limit = minOf(schedulesArray.length(), LockStore.MAX_SCHEDULES)
                for (i in 0 until limit) {
                    val obj = schedulesArray.optJSONObject(i) ?: continue
                    val schedule = LockSchedule.fromJsonObject(obj, selfPackageName) ?: continue
                    add(schedule)
                }
            }
        }

        val profilesArray = json.optJSONArray("profiles")
        val profiles = buildList {
            if (profilesArray != null) {
                val limit = minOf(profilesArray.length(), LockStore.MAX_PROFILES)
                for (i in 0 until limit) {
                    val obj = profilesArray.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim().take(24)
                    if (name.isEmpty()) continue
                    val id = obj.optString("id", "").trim().ifEmpty { UUID.randomUUID().toString() }
                    val pkgsArr = obj.optJSONArray("packages")
                    val pkgs = buildSet {
                        if (pkgsArr != null) {
                            for (j in 0 until pkgsArr.length()) {
                                val pkg = pkgsArr.optString(j, "").trim()
                                if (pkg.isNotEmpty() && pkg != selfPackageName) add(pkg)
                            }
                        }
                    }
                    add(AppProfile(id = id, name = name, packages = pkgs))
                }
            }
        }

        val s = json.optJSONObject("settings")
        return RestoredBackupData(
            exportedAtWallMs = json.optLong("exportedAtWallMs", System.currentTimeMillis()),
            lockedPackages = lockedPackages,
            perAppRelockTimings = perAppRelockTimings,
            schedules = schedules,
            profiles = profiles,
            biometricEnabled = s?.optBooleanOrNull("biometricEnabled"),
            strongBiometricOnlyEnabled = s?.optBooleanOrNull("strongBiometricOnlyEnabled"),
            relockTiming = s?.optStringOrNull("relockTiming")?.let { n ->
                RelockTiming.entries.firstOrNull { it.name == n }
            },
            scrambledKeypadEnabled = s?.optBooleanOrNull("scrambledKeypadEnabled"),
            flipToLockEnabled = s?.optBooleanOrNull("flipToLockEnabled"),
            shakeToLockEnabled = s?.optBooleanOrNull("shakeToLockEnabled"),
            unlockSongDurationSeconds = s?.optIntOrNull("unlockSongDurationSeconds")?.let {
                if (it == 5 || it == 10 || it == 30) it else 10
            },
            unlockSongVolumePercent = s?.optIntOrNull("unlockSongVolumePercent")?.coerceIn(10, 100),
            randomSongClipEnabled = s?.optBooleanOrNull("randomSongClipEnabled"),
            themeMode = s?.optStringOrNull("themeMode")?.let { n ->
                ThemeMode.entries.firstOrNull { it.name == n }
            },
            lockScreenStyle = s?.optStringOrNull("lockScreenStyle")?.let { n ->
                LockScreenStyle.entries.firstOrNull { it.name == n }
            },
            lockScreenMessage = s?.optStringOrNull("lockScreenMessage")
                ?.replace("\n", " ")
                ?.replace("\r", " ")
                ?.trim()
                ?.take(LockStore.MAX_LOCK_MESSAGE_LENGTH),
            keypadAlignment = s?.optStringOrNull("keypadAlignment")?.let { n ->
                KeypadAlignment.entries.firstOrNull { it.name == n }
            },
            mindfulPauseEnabled = s?.optBooleanOrNull("mindfulPauseEnabled"),
            lockOnChargingEnabled = s?.optBooleanOrNull("lockOnChargingEnabled"),
            lockOnPowerSaveEnabled = s?.optBooleanOrNull("lockOnPowerSaveEnabled"),
            keypadHapticsEnabled = s?.optBooleanOrNull("keypadHapticsEnabled"),
            showLockBatteryDateEnabled = s?.optBooleanOrNull("showLockBatteryDateEnabled"),
            bigClockEnabled = s?.optBooleanOrNull("bigClockEnabled"),
            lockedFirstSortEnabled = s?.optBooleanOrNull("lockedFirstSortEnabled"),
            flagSecureEnabled = s?.optBooleanOrNull("flagSecureEnabled"),
            hideAppNameOnLockScreenEnabled = s?.optBooleanOrNull("hideAppNameOnLockScreenEnabled")
        )
    }

    private fun JSONObject.optBooleanOrNull(key: String): Boolean? {
        return if (has(key) && !isNull(key)) optBoolean(key) else null
    }

    private fun JSONObject.optIntOrNull(key: String): Int? {
        return if (has(key) && !isNull(key)) optInt(key) else null
    }

    private fun JSONObject.optStringOrNull(key: String): String? {
        return if (has(key) && !isNull(key)) optString(key) else null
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
        val spec = PBEKeySpec(chars, salt, iterations, KEY_BITS)
        try {
            val factory = SecretKeyFactory.getInstance(algorithm)
            return factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }
}
