package com.example.core

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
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

enum class RelockTiming(val label: String, val durationMs: Long) {
    IMMEDIATELY("Immediately", 0L),
    THIRTY_SECONDS("30 sec", 30_000L),
    ONE_MINUTE("1 min", 60_000L),
    FIVE_MINUTES("5 min", 300_000L),
    SCREEN_OFF_ONLY("Screen off", Long.MAX_VALUE);

    val description: String
        get() = when (this) {
            IMMEDIATELY -> "Relock shortly after leaving the app (ignores brief flickers & dialogs)"
            THIRTY_SECONDS -> "Keep unlocked for 30 seconds after leaving the app"
            ONE_MINUTE -> "Recommended: keeps unlocked for 1 minute after leaving"
            FIVE_MINUTES -> "Keep unlocked for 5 minutes after leaving the app"
            SCREEN_OFF_ONLY -> "Stay unlocked until you turn the screen off or tap Lock now"
        }
}

data class PersistedUnlockSession(
    val packageName: String,
    val expiryElapsedMs: Long,
    val expiryWallMs: Long,
    val bootCount: Int,
    val screenOffOnly: Boolean,
    val isManualTempUnlock: Boolean = false
)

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
    val relockTiming: RelockTiming = RelockTiming.ONE_MINUTE,
    val relockDelay30sEnabled: Boolean = true,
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
    val hideAppNameOnLockScreenEnabled: Boolean = false,
    val failedAttempts: Int = 0,
    val schedules: List<LockSchedule> = emptyList(),
    val perAppRelockTimings: Map<String, RelockTiming> = emptyMap()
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
        val relockTimingName = prefs.getString(KEY_RELOCK_TIMING, null)
        val relockTiming = when {
            relockTimingName != null ->
                RelockTiming.entries.firstOrNull { it.name == relockTimingName } ?: RelockTiming.ONE_MINUTE
            prefs.contains(KEY_RELOCK_DELAY_30S) && prefs.getBoolean(KEY_RELOCK_DELAY_30S, false) ->
                RelockTiming.THIRTY_SECONDS
            else -> RelockTiming.ONE_MINUTE
        }
        return AppSettings(
            isPinSet = isPinSet,
            lockedPackages = locked,
            biometricEnabled = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, true),
            strongBiometricOnlyEnabled = prefs.getBoolean(KEY_STRONG_BIOMETRIC_ONLY, false),
            relockTiming = relockTiming,
            relockDelay30sEnabled = relockTiming != RelockTiming.IMMEDIATELY,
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
            hideAppNameOnLockScreenEnabled = prefs.getBoolean(KEY_HIDE_APP_NAME, false),
            failedAttempts = prefs.getInt(KEY_FAILED_ATTEMPTS, 0),
            schedules = readSchedules(),
            perAppRelockTimings = readPerAppRelockTimings()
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
        prefs.edit {
            if (encrypted != null) {
                putString(KEY_PIN_BLOB_ENC, encrypted)
                remove(KEY_PIN_BLOB_RAW)
            } else {
                putString(KEY_PIN_BLOB_RAW, serialized)
                remove(KEY_PIN_BLOB_ENC)
            }
            putInt(KEY_FAILED_ATTEMPTS, 0)
            clearCooldownLocked(this)
        }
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
        prefs.edit { putStringSet(KEY_LOCKED_PACKAGES, current) }
        refresh()
    }

    fun replaceLockedPackages(packages: Set<String>) {
        val clean = packages.filterNot { it == appContext.packageName }.toSet()
        prefs.edit { putStringSet(KEY_LOCKED_PACKAGES, clean) }
        refresh()
    }

    fun addLockedPackages(packages: Set<String>): Int {
        val current = prefs.getStringSet(KEY_LOCKED_PACKAGES, emptySet())?.toMutableSet() ?: mutableSetOf()
        val before = current.size
        packages.filterNot { it == appContext.packageName }.forEach { current.add(it) }
        prefs.edit { putStringSet(KEY_LOCKED_PACKAGES, current) }
        refresh()
        return (current.size - before).coerceAtLeast(0)
    }

    fun isAppLocked(packageName: String): Boolean {
        return _settings.value.lockedPackages.contains(packageName)
    }

    fun effectiveLockStatus(
        packageName: String,
        nowMillis: Long = System.currentTimeMillis()
    ): EffectiveLockStatus {
        val current = _settings.value
        return LockRuleEvaluator.evaluateNow(
            packageName = packageName,
            isManuallyLocked = current.lockedPackages.contains(packageName),
            schedules = current.schedules,
            nowMillis = nowMillis
        )
    }

    fun isAppEffectivelyLocked(
        packageName: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean = effectiveLockStatus(packageName, nowMillis).isLocked

    fun effectiveRelockTiming(packageName: String): RelockTiming {
        val current = _settings.value
        return LockRuleEvaluator.effectiveRelockTiming(
            packageName = packageName,
            globalTiming = current.relockTiming,
            perAppOverrides = current.perAppRelockTimings
        )
    }

    fun setPerAppRelockTiming(packageName: String, timing: RelockTiming?) {
        if (packageName.isBlank() || packageName == appContext.packageName) return
        val current = readPerAppRelockTimings().toMutableMap()
        if (timing == null) {
            current.remove(packageName)
        } else {
            current[packageName] = timing
        }
        persistPerAppRelockTimings(current)
        refresh()
    }

    fun upsertSchedule(schedule: LockSchedule): Boolean {
        val cleanName = schedule.name.replace("\n", " ").replace("\r", " ").trim().take(MAX_SCHEDULE_NAME_LENGTH)
        if (cleanName.isEmpty()) return false
        val cleanPkgs = schedule.packages.filter { it.isNotBlank() && it != appContext.packageName }.toSet()
        val cleanDays = schedule.daysOfWeek.filter { it in 1..7 }.toSet().ifEmpty { LockSchedule.ALL_DAYS_ISO }
        val normalized = schedule.copy(
            id = schedule.id.ifBlank { UUID.randomUUID().toString() },
            name = cleanName,
            startMinuteOfDay = schedule.startMinuteOfDay.coerceIn(0, 1439),
            endMinuteOfDay = schedule.endMinuteOfDay.coerceIn(0, 1439),
            daysOfWeek = cleanDays,
            packages = cleanPkgs
        )
        val list = readSchedules().toMutableList()
        val idx = list.indexOfFirst { it.id == normalized.id }
        if (idx >= 0) {
            list[idx] = normalized
        } else {
            if (list.size >= MAX_SCHEDULES) return false
            list.add(normalized)
        }
        persistSchedules(list)
        refresh()
        return true
    }

    fun toggleScheduleEnabled(scheduleId: String, enabled: Boolean) {
        val list = readSchedules().map { if (it.id == scheduleId) it.copy(enabled = enabled) else it }
        persistSchedules(list)
        refresh()
    }

    fun deleteSchedule(scheduleId: String) {
        val list = readSchedules().filterNot { it.id == scheduleId }
        persistSchedules(list)
        refresh()
    }

    fun applyRestoredBackup(data: RestoredBackupData) {
        val cleanLocked = data.lockedPackages.filter { it.isNotBlank() && it != appContext.packageName }.toSet()
        val cleanOverrides = data.perAppRelockTimings.filterKeys { it.isNotBlank() && it != appContext.packageName }
        val cleanSchedules = data.schedules.take(MAX_SCHEDULES)
        val cleanProfiles = data.profiles.take(MAX_PROFILES)

        val overridesJson = JSONObject().apply {
            cleanOverrides.forEach { (pkg, timing) -> put(pkg, timing.name) }
        }.toString()
        val schedulesJson = JSONArray().apply {
            cleanSchedules.forEach { put(it.toJsonObject()) }
        }.toString()
        val profilesRaw = cleanProfiles.joinToString(RECORD_SEPARATOR) { profile ->
            val pkgs = profile.packages.joinToString(PACKAGE_SEPARATOR) { sanitizeField(it) }
            "${profile.id}$FIELD_SEPARATOR${sanitizeField(profile.name)}$FIELD_SEPARATOR$pkgs"
        }

        prefs.edit {
            putStringSet(KEY_LOCKED_PACKAGES, cleanLocked)
            putString(KEY_PER_APP_RELOCK_TIMINGS, overridesJson)
            putString(KEY_SCHEDULES, schedulesJson)
            putString(KEY_PROFILES, profilesRaw)
            data.biometricEnabled?.let { putBoolean(KEY_BIOMETRIC_ENABLED, it) }
            data.strongBiometricOnlyEnabled?.let { putBoolean(KEY_STRONG_BIOMETRIC_ONLY, it) }
            data.relockTiming?.let {
                putString(KEY_RELOCK_TIMING, it.name)
                putBoolean(KEY_RELOCK_DELAY_30S, it != RelockTiming.IMMEDIATELY)
            }
            data.scrambledKeypadEnabled?.let { putBoolean(KEY_SCRAMBLED_KEYPAD, it) }
            data.flipToLockEnabled?.let { putBoolean(KEY_FLIP_TO_LOCK, it) }
            data.shakeToLockEnabled?.let { putBoolean(KEY_SHAKE_TO_LOCK, it) }
            data.unlockSongDurationSeconds?.let { putInt(KEY_SONG_DURATION_SEC, it) }
            data.unlockSongVolumePercent?.let { putInt(KEY_SONG_VOLUME_PERCENT, it) }
            data.randomSongClipEnabled?.let { putBoolean(KEY_RANDOM_SONG_CLIP, it) }
            data.themeMode?.let { putString(KEY_THEME_MODE, it.name) }
            data.lockScreenStyle?.let { putString(KEY_LOCK_STYLE, it.name) }
            data.lockScreenMessage?.let { putString(KEY_LOCK_MESSAGE, it) }
            data.keypadAlignment?.let { putString(KEY_KEYPAD_ALIGNMENT, it.name) }
            data.mindfulPauseEnabled?.let { putBoolean(KEY_MINDFUL_PAUSE, it) }
            data.lockOnChargingEnabled?.let { putBoolean(KEY_LOCK_ON_CHARGING, it) }
            data.lockOnPowerSaveEnabled?.let { putBoolean(KEY_LOCK_ON_POWER_SAVE, it) }
            data.keypadHapticsEnabled?.let { putBoolean(KEY_KEYPAD_HAPTICS, it) }
            data.showLockBatteryDateEnabled?.let { putBoolean(KEY_LOCK_BATTERY_DATE, it) }
            data.bigClockEnabled?.let { putBoolean(KEY_BIG_CLOCK, it) }
            data.lockedFirstSortEnabled?.let { putBoolean(KEY_LOCKED_FIRST_SORT, it) }
            data.flagSecureEnabled?.let { putBoolean(KEY_FLAG_SECURE, it) }
            data.hideAppNameOnLockScreenEnabled?.let { putBoolean(KEY_HIDE_APP_NAME, it) }
        }
        _profiles.value = cleanProfiles
        refresh()
    }

    private fun readSchedules(): List<LockSchedule> {
        val raw = prefs.getString(KEY_SCHEDULES, null) ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val schedule = LockSchedule.fromJsonObject(obj, appContext.packageName) ?: continue
                    add(schedule)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persistSchedules(list: List<LockSchedule>) {
        if (list.isEmpty()) {
            prefs.edit { remove(KEY_SCHEDULES) }
            return
        }
        val json = JSONArray().apply {
            list.take(MAX_SCHEDULES).forEach { put(it.toJsonObject()) }
        }.toString()
        prefs.edit { putString(KEY_SCHEDULES, json) }
    }

    private fun readPerAppRelockTimings(): Map<String, RelockTiming> {
        val raw = prefs.getString(KEY_PER_APP_RELOCK_TIMINGS, null) ?: return emptyMap()
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val pkg = keys.next().trim()
                    if (pkg.isEmpty() || pkg == appContext.packageName) continue
                    val name = obj.optString(pkg, "")
                    val timing = RelockTiming.entries.firstOrNull { it.name == name } ?: continue
                    put(pkg, timing)
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun persistPerAppRelockTimings(map: Map<String, RelockTiming>) {
        if (map.isEmpty()) {
            prefs.edit { remove(KEY_PER_APP_RELOCK_TIMINGS) }
            return
        }
        val json = JSONObject().apply {
            map.forEach { (pkg, timing) ->
                if (pkg.isNotBlank() && pkg != appContext.packageName) {
                    put(pkg, timing.name)
                }
            }
        }.toString()
        prefs.edit { putString(KEY_PER_APP_RELOCK_TIMINGS, json) }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_BIOMETRIC_ENABLED, enabled) }
        refresh()
    }

    fun setRelockTiming(timing: RelockTiming) {
        prefs.edit {
            putString(KEY_RELOCK_TIMING, timing.name)
            putBoolean(KEY_RELOCK_DELAY_30S, timing != RelockTiming.IMMEDIATELY)
        }
        refresh()
    }

    fun setRelockDelay30sEnabled(enabled: Boolean) {
        setRelockTiming(if (enabled) RelockTiming.THIRTY_SECONDS else RelockTiming.IMMEDIATELY)
    }

    fun setScrambledKeypadEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SCRAMBLED_KEYPAD, enabled) }
        refresh()
    }

    fun setFlipToLockEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_FLIP_TO_LOCK, enabled) }
        refresh()
    }

    fun setUnlockSongEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SONG_ENABLED, enabled) }
        refresh()
    }

    fun setUnlockSong(uri: String?, title: String?) {
        prefs.edit {
            if (uri != null) {
                putString(KEY_SONG_URI, uri)
                putString(KEY_SONG_TITLE, title ?: "Selected audio")
            } else {
                remove(KEY_SONG_URI)
                remove(KEY_SONG_TITLE)
                putBoolean(KEY_SONG_ENABLED, false)
            }
        }
        refresh()
    }

    fun setUnlockSongDurationSeconds(seconds: Int) {
        val clamped = if (seconds == 5 || seconds == 10 || seconds == 30) seconds else 10
        prefs.edit { putInt(KEY_SONG_DURATION_SEC, clamped) }
        refresh()
    }

    fun setUnlockSongVolumePercent(percent: Int) {
        prefs.edit { putInt(KEY_SONG_VOLUME_PERCENT, percent.coerceIn(10, 100)) }
        refresh()
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit { putString(KEY_THEME_MODE, mode.name) }
        refresh()
    }

    fun setLockScreenStyle(style: LockScreenStyle) {
        prefs.edit { putString(KEY_LOCK_STYLE, style.name) }
        refresh()
    }

    fun setLockScreenMessage(message: String) {
        val sanitized = message
            .replace("\n", " ")
            .replace("\r", " ")
            .trim()
            .take(MAX_LOCK_MESSAGE_LENGTH)
        prefs.edit { putString(KEY_LOCK_MESSAGE, sanitized) }
        refresh()
    }

    fun setFlagSecureEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_FLAG_SECURE, enabled) }
        refresh()
    }

    fun setHideAppNameOnLockScreenEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_HIDE_APP_NAME, enabled) }
        refresh()
    }

    fun setRandomSongClipEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_RANDOM_SONG_CLIP, enabled) }
        refresh()
    }

    fun setKeypadAlignment(alignment: KeypadAlignment) {
        prefs.edit { putString(KEY_KEYPAD_ALIGNMENT, alignment.name) }
        refresh()
    }

    fun setMindfulPauseEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_MINDFUL_PAUSE, enabled) }
        refresh()
    }

    fun setLockOnChargingEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_LOCK_ON_CHARGING, enabled) }
        refresh()
    }

    fun setStrongBiometricOnlyEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_STRONG_BIOMETRIC_ONLY, enabled) }
        refresh()
    }

    fun setShakeToLockEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SHAKE_TO_LOCK, enabled) }
        refresh()
    }

    fun setLockOnPowerSaveEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_LOCK_ON_POWER_SAVE, enabled) }
        refresh()
    }

    fun setBigClockEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_BIG_CLOCK, enabled) }
        refresh()
    }

    fun setKeypadHapticsEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_KEYPAD_HAPTICS, enabled) }
        refresh()
    }

    fun setShowLockBatteryDateEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_LOCK_BATTERY_DATE, enabled) }
        refresh()
    }

    fun setLockedFirstSortEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_LOCKED_FIRST_SORT, enabled) }
        refresh()
    }

    fun recordFailedPinAttempt(appLabel: String = "OneLock"): Long {
        val prev = prefs.getInt(KEY_FAILED_ATTEMPTS, 0)
        val decision = PinSecurityManager.computeCooldownAfterFailure(prev)
        prefs.edit {
            putInt(KEY_FAILED_ATTEMPTS, decision.failedAttempts)
            if (decision.cooldownDurationMs > 0L) {
                val nowWall = System.currentTimeMillis()
                val nowElapsed = SystemClock.elapsedRealtime()
                putLong(KEY_COOLDOWN_END_WALL_MS, nowWall + decision.cooldownDurationMs)
                putLong(KEY_COOLDOWN_END_ELAPSED_MS, nowElapsed + decision.cooldownDurationMs)
                putLong(KEY_COOLDOWN_DURATION_MS, decision.cooldownDurationMs)
                putInt(KEY_COOLDOWN_BOOT_COUNT, readBootCount())
            }
        }
        appendAttemptLog(appLabel = appLabel, failedCount = decision.failedAttempts)
        refresh()
        return decision.cooldownDurationMs
    }

    fun resetFailedAttempts() {
        prefs.edit {
            putInt(KEY_FAILED_ATTEMPTS, 0)
            clearCooldownLocked(this)
        }
        refresh()
    }

    fun clearAttemptLogs() {
        prefs.edit { remove(KEY_ATTEMPT_LOGS) }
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
        prefs.edit { putString(KEY_ATTEMPT_LOGS, raw) }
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
            if (parsed.isEmpty()) {
                prefs.edit { remove(KEY_ATTEMPT_LOGS) }
            } else {
                val cleaned = parsed.joinToString(RECORD_SEPARATOR) {
                    "${it.timestampMs}$FIELD_SEPARATOR${it.appLabel}$FIELD_SEPARATOR${it.failedCount}"
                }
                prefs.edit { putString(KEY_ATTEMPT_LOGS, cleaned) }
            }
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

    fun updateProfile(profileId: String, newName: String, newPackages: Set<String>): Boolean {
        val cleanName = sanitizeField(newName.trim()).take(24)
        if (cleanName.isEmpty()) return false
        val cleanPkgs = newPackages.filterNot { it == appContext.packageName || it.isBlank() }.toSet()
        val current = readProfiles().toMutableList()
        val idx = current.indexOfFirst { it.id == profileId }
        if (idx < 0) return false
        // Avoid duplicate names with other profiles
        val duplicateIdx = current.indexOfFirst {
            it.id != profileId && it.name.equals(cleanName, ignoreCase = true)
        }
        if (duplicateIdx >= 0) return false
        current[idx] = current[idx].copy(name = cleanName, packages = cleanPkgs)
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
        prefs.edit { putString(KEY_PROFILES, raw) }
        _profiles.value = list
    }

    private fun readProfiles(): List<AppProfile> {
        val raw = prefs.getString(KEY_PROFILES, null) ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return raw.split(RECORD_SEPARATOR).mapNotNull { line ->
            val parts = line.split(FIELD_SEPARATOR)
            if (parts.size < 3) return@mapNotNull null
            val pkgs = if (parts[2].isBlank()) {
                emptySet()
            } else {
                parts[2]
                    .split(PACKAGE_SEPARATOR)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && it != appContext.packageName }
                    .toSet()
            }
            AppProfile(id = parts[0], name = parts[1], packages = pkgs)
        }
    }

    fun saveActiveUnlocks(sessions: Map<String, PersistedUnlockSession>) {
        if (sessions.isEmpty()) {
            prefs.edit { remove(KEY_ACTIVE_UNLOCKS) }
            return
        }
        val raw = sessions.values.joinToString(RECORD_SEPARATOR) { s ->
            listOf(
                sanitizeField(s.packageName),
                s.expiryElapsedMs.toString(),
                s.expiryWallMs.toString(),
                s.bootCount.toString(),
                if (s.screenOffOnly) "1" else "0",
                if (s.isManualTempUnlock) "1" else "0"
            ).joinToString(FIELD_SEPARATOR)
        }
        prefs.edit { putString(KEY_ACTIVE_UNLOCKS, raw) }
    }

    fun loadActiveUnlocks(): Map<String, PersistedUnlockSession> {
        val raw = prefs.getString(KEY_ACTIVE_UNLOCKS, null) ?: return emptyMap()
        if (raw.isBlank()) return emptyMap()
        val result = mutableMapOf<String, PersistedUnlockSession>()
        raw.split(RECORD_SEPARATOR).forEach { line ->
            val parts = line.split(FIELD_SEPARATOR)
            if (parts.size < 5) return@forEach
            val pkg = parts[0]
            if (pkg.isBlank() || pkg == appContext.packageName) return@forEach
            val expiryElapsed = parts[1].toLongOrNull() ?: return@forEach
            val expiryWall = parts[2].toLongOrNull() ?: return@forEach
            val bootCount = parts[3].toIntOrNull() ?: -1
            val screenOffOnly = parts[4] == "1"
            val isManualTemp = parts.getOrNull(5) == "1"
            result[pkg] = PersistedUnlockSession(
                packageName = pkg,
                expiryElapsedMs = expiryElapsed,
                expiryWallMs = expiryWall,
                bootCount = bootCount,
                screenOffOnly = screenOffOnly,
                isManualTempUnlock = isManualTemp
            )
        }
        return result
    }

    fun clearPersistedUnlocks() {
        prefs.edit { remove(KEY_ACTIVE_UNLOCKS) }
    }

    fun getBootCount(): Int = readBootCount()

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
            prefs.edit {
                clearCooldownLocked(this)
            }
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
        const val MAX_SCHEDULES = 12
        const val MAX_SCHEDULE_NAME_LENGTH = 28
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
        private const val KEY_RELOCK_TIMING = "relock_timing"
        private const val KEY_ACTIVE_UNLOCKS = "active_unlocks"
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
        private const val KEY_HIDE_APP_NAME = "hide_app_name_on_lock"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        private const val KEY_COOLDOWN_END_WALL_MS = "cooldown_end_wall_ms"
        private const val KEY_COOLDOWN_END_ELAPSED_MS = "cooldown_end_elapsed_ms"
        private const val KEY_COOLDOWN_DURATION_MS = "cooldown_duration_ms"
        private const val KEY_COOLDOWN_BOOT_COUNT = "cooldown_boot_count"
        private const val KEY_ATTEMPT_LOGS = "attempt_logs"
        private const val KEY_PROFILES = "saved_profiles"
        private const val KEY_SCHEDULES = "lock_schedules_json"
        private const val KEY_PER_APP_RELOCK_TIMINGS = "per_app_relock_timings_json"

        @Volatile
        private var instance: LockStore? = null

        fun getInstance(context: Context): LockStore {
            return instance ?: synchronized(this) {
                instance ?: LockStore(context.applicationContext).also { instance = it }
            }
        }
    }
}
