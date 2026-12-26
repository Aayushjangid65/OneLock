package com.example.core

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class LockScreenStyle(val label: String) {
    ONE_UI("One UI"),
    AMOLED("AMOLED"),
    COBALT("Ocean"),
    EMERALD("Emerald"),
    SUNSET("Sunset")
}

enum class KeypadAlignment(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right")
}

data class AttemptLogEntry(
    val timestampMs: Long,
    val appLabel: String,
    val failedCount: Int
)

data class AppProfile(
    val id: String,
    val name: String,
    val packages: Set<String>
)

data class AppSettings(
    val isPinSet: Boolean = false,
    val lockedPackages: Set<String> = emptySet(),
    val biometricEnabled: Boolean = true,
    val strongBiometricOnlyEnabled: Boolean = false,
    val relockDelay30sEnabled: Boolean = false,
    val scrambledKeypadEnabled: Boolean = false,
    val flipToLockEnabled: Boolean = false,
    val shakeToLockEnabled: Boolean = false,
    val unlockSongEnabled: Boolean = false,
    val unlockSongUri: String? = null,
    val unlockSongTitle: String? = null,
    val unlockSongDurationSeconds: Int = 10,
    val unlockSongVolumePercent: Int = 80,
    val randomSongClipEnabled: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val lockScreenStyle: LockScreenStyle = LockScreenStyle.ONE_UI,
    val lockScreenMessage: String = "",
    val keypadAlignment: KeypadAlignment = KeypadAlignment.CENTER,
    val mindfulPauseEnabled: Boolean = false,
    val lockOnChargingEnabled: Boolean = false,
    val lockOnPowerSaveEnabled: Boolean = false,
    val keypadHapticsEnabled: Boolean = true,
    val showLockBatteryDateEnabled: Boolean = true,
    val bigClockEnabled: Boolean = true,
    val lockedFirstSortEnabled: Boolean = true,
    val flagSecureEnabled: Boolean = false,
    val failedAttempts: Int = 0
)

/**
 * Private offline preferences store with reactive StateFlow updates,
 * AndroidKeyStore-wrapped PBKDF2 PIN credentials, wrong-attempt logs, and quick profiles.
 */
class LockStore private constructor(private val appContext: Context) {

    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _attemptLogs = MutableStateFlow(readAttemptLogs())
    val attemptLogs: StateFlow<List<AttemptLogEntry>> = _attemptLogs.asStateFlow()

    private val _profiles = MutableStateFlow(readProfiles())
    val profiles: StateFlow<List<AppProfile>> = _profiles.asStateFlow()

    private fun readSettings(): AppSettings {
        val isPinSet = loadPinRecord() != null
        val locked = prefs.getStringSet(KEY_LOCKED_PACKAGES, emptySet())?.toSet() ?: emptySet()
        val themeName = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        val themeMode = ThemeMode.entries.firstOrNull { it.name == themeName } ?: ThemeMode.SYSTEM
        val styleName = prefs.getString(KEY_LOCK_STYLE, LockScreenStyle.ONE_UI.name)
        val lockStyle = LockScreenStyle.entries.firstOrNull { it.name == styleName } ?: LockScreenStyle.ONE_UI
        val alignName = prefs.getString(KEY_KEYPAD_ALIGNMENT, KeypadAlignment.CENTER.name)
        val keypadAlign = KeypadAlignment.entries.firstOrNull { it.name == alignName } ?: KeypadAlignment.CENTER
        val duration = prefs.getInt(KEY_SONG_DURATION_SEC, 10).let {
            if (it == 5 || it == 10 || it == 30) it else 10
        }
        val volume = prefs.getInt(KEY_SONG_VOLUME_PERCENT, 80).coerceIn(10, 100)
        return AppSettings(
            isPinSet = isPinSet,
            lockedPackages = locked,
            biometricEnabled = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, true),
            strongBiometricOnlyEnabled = prefs.getBoolean(KEY_STRONG_BIOMETRIC_ONLY, false),
            relockDelay30sEnabled = prefs.getBoolean(KEY_RELOCK_DELAY_30S, false),
            scrambledKeypadEnabled = prefs.getBoolean(KEY_SCRAMBLED_KEYPAD, false),
            flipToLockEnabled = prefs.getBoolean(KEY_FLIP_TO_LOCK, false),
            shakeToLockEnabled = prefs.getBoolean(KEY_SHAKE_TO_LOCK, false),
            unlockSongEnabled = prefs.getBoolean(KEY_SONG_ENABLED, false),
            unlockSongUri = prefs.getString(KEY_SONG_URI, null),
            unlockSongTitle = prefs.getString(KEY_SONG_TITLE, null),
            unlockSongDurationSeconds = duration,
            unlockSongVolumePercent = volume,
            randomSongClipEnabled = prefs.getBoolean(KEY_RANDOM_SONG_CLIP, false),
            themeMode = themeMode,
            lockScreenStyle = lockStyle,
            lockScreenMessage = prefs.getString(KEY_LOCK_MESSAGE, "").orEmpty(),
            keypadAlignment = keypadAlign,
            mindfulPauseEnabled = prefs.getBoolean(KEY_MINDFUL_PAUSE, false),
            lockOnChargingEnabled = prefs.getBoolean(KEY_LOCK_ON_CHARGING, false),
            lockOnPowerSaveEnabled = prefs.getBoolean(KEY_LOCK_ON_POWER_SAVE, false),
            keypadHapticsEnabled = prefs.getBoolean(KEY_KEYPAD_HAPTICS, true),
            showLockBatteryDateEnabled = prefs.getBoolean(KEY_LOCK_BATTERY_DATE, true),
            bigClockEnabled = prefs.getBoolean(KEY_BIG_CLOCK, true),
            lockedFirstSortEnabled = prefs.getBoolean(KEY_LOCKED_FIRST_SORT, true),
            flagSecureEnabled = prefs.getBoolean(KEY_FLAG_SECURE, false),
            failedAttempts = prefs.getInt(KEY_FAILED_ATTEMPTS, 0)
        )
    }

    private fun refresh() {
        _settings.value = readSettings()
    }

    fun saveNewPin(pin: String) {
        val record = PinSecurityManager.hashPin(pin)
        val serialized = listOf(
            record.algorithm,
            record.iterations.toString(),
            record.saltBase64,
            record.hashBase64
        ).joinToString(FIELD_SEPARATOR)

        val encrypted = PinSecurityManager.encryptWithKeystore(serialized)
        val editor = prefs.edit()
        if (encrypted != null) {
            editor.putString(KEY_PIN_BLOB_ENC, encrypted)
            editor.remove(KEY_PIN_BLOB_RAW)
        } else {
            editor.putString(KEY_PIN_BLOB_RAW, serialized)
            editor.remove(KEY_PIN_BLOB_ENC)
        }
        editor.putInt(KEY_FAILED_ATTEMPTS, 0)
        clearCooldownLocked(editor)
        editor.commit()
        refresh()
    }

    fun verifyPin(pin: String): Boolean {
        val record = loadPinRecord() ?: return false
        return PinSecurityManager.verifyPin(pin, record)
    }

    private fun loadPinRecord(): PinSecurityManager.PinHashRecord? {
        val encrypted = prefs.getString(KEY_PIN_BLOB_ENC, null)
        val payload = when {
            !encrypted.isNullOrEmpty() -> PinSecurityManager.decryptWithKeystore(encrypted)
            else -> prefs.getString(KEY_PIN_BLOB_RAW, null)
        } ?: return null

        val parts = payload.split(FIELD_SEPARATOR)
        if (parts.size != 4) return null
        val iterations = parts[1].toIntOrNull() ?: return null
        return PinSecurityManager.PinHashRecord(
            algorithm = parts[0],
            iterations = iterations,
            saltBase64 = parts[2],
            hashBase64 = parts[3]
        )
    }

    fun setAppLocked(packageName: String, locked: Boolean) {
        if (packageName == appContext.packageName) return
        val current = prefs.getStringSet(KEY_LOCKED_PACKAGES, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (locked) current.add(packageName) else current.remove(packageName)
        prefs.edit().putStringSet(KEY_LOCKED_PACKAGES, current).apply()
        refresh()
    }

    fun replaceLockedPackages(packages: Set<String>) {
        val clean = packages.filterNot { it == appContext.packageName }.toSet()
        prefs.edit().putStringSet(KEY_LOCKED_PACKAGES, clean).apply()
        refresh()
    }

    fun addLockedPackages(packages: Set<String>): Int {
        val current = prefs.getStringSet(KEY_LOCKED_PACKAGES, emptySet())?.toMutableSet() ?: mutableSetOf()
        val before = current.size
        packages.filterNot { it == appContext.packageName }.forEach { current.add(it) }
        prefs.edit().putStringSet(KEY_LOCKED_PACKAGES, current).apply()
        refresh()
        return (current.size - before).coerceAtLeast(0)
    }

    fun isAppLocked(packageName: String): Boolean {
        return _settings.value.lockedPackages.contains(packageName)
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).apply()
        refresh()
    }

    fun setRelockDelay30sEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_RELOCK_DELAY_30S, enabled).apply()
        refresh()
    }

    fun setScrambledKeypadEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SCRAMBLED_KEYPAD, enabled).apply()
        refresh()
    }

    fun setFlipToLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FLIP_TO_LOCK, enabled).apply()
        refresh()
    }

    fun setUnlockSongEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SONG_ENABLED, enabled).apply()
        refresh()
    }

    fun setUnlockSong(uri: String?, title: String?) {
        prefs.edit().apply {
            if (uri != null) {
                putString(KEY_SONG_URI, uri)
                putString(KEY_SONG_TITLE, title ?: "Selected audio")
            } else {
                remove(KEY_SONG_URI)
                remove(KEY_SONG_TITLE)
                putBoolean(KEY_SONG_ENABLED, false)
            }
        }.apply()
        refresh()
    }

    fun setUnlockSongDurationSeconds(seconds: Int) {
        val clamped = if (seconds == 5 || seconds == 10 || seconds == 30) seconds else 10
        prefs.edit().putInt(KEY_SONG_DURATION_SEC, clamped).apply()
        refresh()
    }

    fun setUnlockSongVolumePercent(percent: Int) {
        prefs.edit().putInt(KEY_SONG_VOLUME_PERCENT, percent.coerceIn(10, 100)).apply()
        refresh()
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        refresh()
    }

    fun setLockScreenStyle(style: LockScreenStyle) {
        prefs.edit().putString(KEY_LOCK_STYLE, style.name).apply()
        refresh()
    }

    fun setLockScreenMessage(message: String) {
        val sanitized = message
            .replace("\n", " ")
            .replace("\r", " ")
            .trim()
            .take(MAX_LOCK_MESSAGE_LENGTH)
        prefs.edit().putString(KEY_LOCK_MESSAGE, sanitized).apply()
        refresh()
    }

    fun setFlagSecureEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FLAG_SECURE, enabled).apply()
        refresh()
    }

    fun setRandomSongClipEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_RANDOM_SONG_CLIP, enabled).apply()
        refresh()
    }

    fun setKeypadAlignment(alignment: KeypadAlignment) {
        prefs.edit().putString(KEY_KEYPAD_ALIGNMENT, alignment.name).apply()
        refresh()
    }

    fun setMindfulPauseEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MINDFUL_PAUSE, enabled).apply()
        refresh()
    }

    fun setLockOnChargingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCK_ON_CHARGING, enabled).apply()
        refresh()
    }

    fun setStrongBiometricOnlyEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_STRONG_BIOMETRIC_ONLY, enabled).apply()
        refresh()
    }

    fun setShakeToLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHAKE_TO_LOCK, enabled).apply()
        refresh()
    }

    fun setLockOnPowerSaveEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCK_ON_POWER_SAVE, enabled).apply()
        refresh()
    }

    fun setBigClockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIG_CLOCK, enabled).apply()
        refresh()
    }

    fun setKeypadHapticsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KEYPAD_HAPTICS, enabled).apply()
        refresh()
    }

    fun setShowLockBatteryDateEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCK_BATTERY_DATE, enabled).apply()
        refresh()
    }

    fun setLockedFirstSortEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCKED_FIRST_SORT, enabled).apply()
        refresh()
    }

    fun recordFailedPinAttempt(appLabel: String = "OneLock"): Long {
        val prev = prefs.getInt(KEY_FAILED_ATTEMPTS, 0)
        val decision = PinSecurityManager.computeCooldownAfterFailure(prev)
        val editor = prefs.edit().putInt(KEY_FAILED_ATTEMPTS, decision.failedAttempts)
        if (decision.cooldownDurationMs > 0L) {
            val nowWall = System.currentTimeMillis()
            val nowElapsed = SystemClock.elapsedRealtime()
            editor.putLong(KEY_COOLDOWN_END_WALL_MS, nowWall + decision.cooldownDurationMs)
            editor.putLong(KEY_COOLDOWN_END_ELAPSED_MS, nowElapsed + decision.cooldownDurationMs)
            editor.putLong(KEY_COOLDOWN_DURATION_MS, decision.cooldownDurationMs)
            editor.putInt(KEY_COOLDOWN_BOOT_COUNT, readBootCount())
        }
        editor.commit()
        appendAttemptLog(appLabel = appLabel, failedCount = decision.failedAttempts)
        refresh()
        return decision.cooldownDurationMs
    }

    fun resetFailedAttempts() {
        val editor = prefs.edit().putInt(KEY_FAILED_ATTEMPTS, 0)
        clearCooldownLocked(editor)
        editor.commit()
        refresh()
    }

    fun clearAttemptLogs() {
        prefs.edit().remove(KEY_ATTEMPT_LOGS).apply()
        _attemptLogs.value = emptyList()
    }

    private fun appendAttemptLog(appLabel: String, failedCount: Int) {
        val cleanLabel = sanitizeField(appLabel.ifBlank { "Locked app" }).take(40)
        val newEntry = AttemptLogEntry(
            timestampMs = System.currentTimeMillis(),
            appLabel = cleanLabel,
            failedCount = failedCount
        )
        val updated = (listOf(newEntry) + readAttemptLogs()).take(MAX_ATTEMPT_LOGS)
        val raw = updated.joinToString(RECORD_SEPARATOR) {
            "${it.timestampMs}$FIELD_SEPARATOR${it.appLabel}$FIELD_SEPARATOR${it.failedCount}"
        }
        prefs.edit().putString(KEY_ATTEMPT_LOGS, raw).apply()
        _attemptLogs.value = updated
    }

    private fun readAttemptLogs(): List<AttemptLogEntry> {
        val raw = prefs.getString(KEY_ATTEMPT_LOGS, null) ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        val cutoff = System.currentTimeMillis() - ATTEMPT_LOG_RETENTION_MS
        val parsed = raw.split(RECORD_SEPARATOR).mapNotNull { line ->
            val parts = line.split(FIELD_SEPARATOR)
            if (parts.size != 3) return@mapNotNull null
            val ts = parts[0].toLongOrNull() ?: return@mapNotNull null
            val count = parts[2].toIntOrNull() ?: return@mapNotNull null
            if (ts < cutoff) return@mapNotNull null
            AttemptLogEntry(timestampMs = ts, appLabel = parts[1], failedCount = count)
        }
        if (parsed.size != raw.split(RECORD_SEPARATOR).size) {
            val cleaned = parsed.joinToString(RECORD_SEPARATOR) {
                "${it.timestampMs}$FIELD_SEPARATOR${it.appLabel}$FIELD_SEPARATOR${it.failedCount}"
            }
            prefs.edit().putString(KEY_ATTEMPT_LOGS, cleaned).apply()
        }
        return parsed
    }

    fun saveProfile(name: String, packages: Set<String>): Boolean {
        val cleanName = sanitizeField(name.trim()).take(24)
        if (cleanName.isEmpty()) return false
        val cleanPkgs = packages.filterNot { it == appContext.packageName || it.isBlank() }.toSet()
        val current = readProfiles().toMutableList()
        val existingIdx = current.indexOfFirst { it.name.equals(cleanName, ignoreCase = true) }
        val profile = AppProfile(
            id = if (existingIdx >= 0) current[existingIdx].id else UUID.randomUUID().toString(),
            name = cleanName,
            packages = cleanPkgs
        )
        if (existingIdx >= 0) {
            current[existingIdx] = profile
        } else {
            if (current.size >= MAX_PROFILES) return false
            current.add(profile)
        }
        persistProfiles(current)
        return true
    }

    fun deleteProfile(profileId: String) {
        val updated = readProfiles().filterNot { it.id == profileId }
        persistProfiles(updated)
    }

    private fun persistProfiles(list: List<AppProfile>) {
        val raw = list.joinToString(RECORD_SEPARATOR) { profile ->
            val pkgs = profile.packages.joinToString(PACKAGE_SEPARATOR) { sanitizeField(it) }
            "${profile.id}$FIELD_SEPARATOR${sanitizeField(profile.name)}$FIELD_SEPARATOR$pkgs"
        }
        prefs.edit().putString(KEY_PROFILES, raw).apply()
        _profiles.value = list
    }

    private fun readProfiles(): List<AppProfile> {
        val raw = prefs.getString(KEY_PROFILES, null) ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return raw.split(RECORD_SEPARATOR).mapNotNull { line ->
            val parts = line.split(FIELD_SEPARATOR)
            if (parts.size < 3) return@mapNotNull null
            val pkgs = if (parts[2].isBlank()) emptySet() else parts[2].split(PACKAGE_SEPARATOR).toSet()
            AppProfile(id = parts[0], name = parts[1], packages = pkgs)
        }
    }

    private fun sanitizeField(value: String): String {
        return value
            .replace(FIELD_SEPARATOR, " ")
            .replace(RECORD_SEPARATOR, " ")
            .replace(PACKAGE_SEPARATOR, " ")
            .replace("\n", " ")
            .replace("\r", " ")
    }

    fun getRemainingCooldownMs(): Long {
        val duration = prefs.getLong(KEY_COOLDOWN_DURATION_MS, 0L)
        if (duration <= 0L) return 0L

        val savedBootCount = prefs.getInt(KEY_COOLDOWN_BOOT_COUNT, -1)
        val currentBootCount = readBootCount()

        val remaining = if (savedBootCount != -1 && currentBootCount != -1 && savedBootCount == currentBootCount) {
            val endElapsed = prefs.getLong(KEY_COOLDOWN_END_ELAPSED_MS, 0L)
            endElapsed - SystemClock.elapsedRealtime()
        } else {
            val endWall = prefs.getLong(KEY_COOLDOWN_END_WALL_MS, 0L)
            endWall - System.currentTimeMillis()
        }

        if (remaining <= 0L) {
            val editor = prefs.edit()
            clearCooldownLocked(editor)
            editor.apply()
            return 0L
        }
        return max(0L, min(remaining, duration))
    }

    private fun clearCooldownLocked(editor: SharedPreferences.Editor) {
        editor.remove(KEY_COOLDOWN_END_WALL_MS)
        editor.remove(KEY_COOLDOWN_END_ELAPSED_MS)
        editor.remove(KEY_COOLDOWN_DURATION_MS)
        editor.remove(KEY_COOLDOWN_BOOT_COUNT)
    }

    private fun readBootCount(): Int {
        return runCatching {
            Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT)
        }.getOrDefault(-1)
    }

    companion object {
        const val MAX_LOCK_MESSAGE_LENGTH = 50
        const val MAX_ATTEMPT_LOGS = 50
        const val MAX_PROFILES = 6
        private const val ATTEMPT_LOG_RETENTION_MS = 7L * 24L * 60L * 60L * 1000L

        private const val PREFS_NAME = "aj_lock_secure_prefs"
        private const val FIELD_SEPARATOR = "|"
        private const val RECORD_SEPARATOR = "\n"
        private const val PACKAGE_SEPARATOR = ","

        private const val KEY_PIN_BLOB_ENC = "pin_blob_enc"
        private const val KEY_PIN_BLOB_RAW = "pin_blob_raw"
        private const val KEY_LOCKED_PACKAGES = "locked_packages"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        private const val KEY_STRONG_BIOMETRIC_ONLY = "strong_biometric_only"
        private const val KEY_RELOCK_DELAY_30S = "relock_delay_30s"
        private const val KEY_SCRAMBLED_KEYPAD = "scrambled_keypad"
        private const val KEY_FLIP_TO_LOCK = "flip_to_lock"
        private const val KEY_SHAKE_TO_LOCK = "shake_to_lock"
        private const val KEY_SONG_ENABLED = "song_enabled"
        private const val KEY_SONG_URI = "song_uri"
        private const val KEY_SONG_TITLE = "song_title"
        private const val KEY_SONG_DURATION_SEC = "song_duration_sec"
        private const val KEY_SONG_VOLUME_PERCENT = "song_volume_percent"
        private const val KEY_RANDOM_SONG_CLIP = "random_song_clip"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_LOCK_STYLE = "lock_style"
        private const val KEY_LOCK_MESSAGE = "lock_message"
        private const val KEY_KEYPAD_ALIGNMENT = "keypad_alignment"
        private const val KEY_MINDFUL_PAUSE = "mindful_pause"
        private const val KEY_LOCK_ON_CHARGING = "lock_on_charging"
        private const val KEY_LOCK_ON_POWER_SAVE = "lock_on_power_save"
        private const val KEY_KEYPAD_HAPTICS = "keypad_haptics"
        private const val KEY_LOCK_BATTERY_DATE = "lock_battery_date"
        private const val KEY_BIG_CLOCK = "big_clock"
        private const val KEY_LOCKED_FIRST_SORT = "locked_first_sort"
        private const val KEY_FLAG_SECURE = "flag_secure"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        private const val KEY_COOLDOWN_END_WALL_MS = "cooldown_end_wall_ms"
        private const val KEY_COOLDOWN_END_ELAPSED_MS = "cooldown_end_elapsed_ms"
        private const val KEY_COOLDOWN_DURATION_MS = "cooldown_duration_ms"
        private const val KEY_COOLDOWN_BOOT_COUNT = "cooldown_boot_count"
        private const val KEY_ATTEMPT_LOGS = "attempt_logs"
        private const val KEY_PROFILES = "saved_profiles"

        @Volatile
        private var instance: LockStore? = null

        fun getInstance(context: Context): LockStore {
            return instance ?: synchronized(this) {
                instance ?: LockStore(context.applicationContext).also { instance = it }
            }
        }
    }
}
