package com.example.core

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.example.ui.lock.LockScreenActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Coordinates per-package unlock sessions (never per-activity/screen), transient window
 * filtering, configurable re-lock timing, 5-minute temporary unlocks, process-death
 * persistence, screen-off relocking, Quick Settings "Lock now", and audio stop on exit.
 */
object LockStateManager {
    const val RELOCK_DELAY_MS = 30_000L
    const val TEMP_UNLOCK_FIVE_MIN_MS = 5L * 60L * 1000L
    const val TRANSIENT_LEAVE_GRACE_MS = 2_000L
    private const val PROMPT_DEBOUNCE_MS = 1_200L

    private val unlockedSessions = ConcurrentHashMap<String, PersistedUnlockSession>()

    @Volatile
    internal var elapsedRealtimeProvider: () -> Long = { SystemClock.elapsedRealtime() }

    @Volatile
    internal var wallTimeProvider: () -> Long = { System.currentTimeMillis() }

    @Volatile
    var currentForegroundPackage: String? = null
        private set

    @Volatile
    var activeUnlockedPackage: String? = null
        private set

    @Volatile
    var lastLockPromptTarget: String? = null
        private set

    @Volatile
    private var lastPromptAtElapsedMs: Long = 0L

    @Volatile
    var isAwaitingExternalSystemFlow: Boolean = false

    @Volatile
    var isBiometricPromptActive: Boolean = false

    @Volatile
    var isLockScreenVisible: Boolean = false

    @Volatile
    var visibleLockTargetPackage: String? = null

    private val _isMainSessionAuthenticated = MutableStateFlow(false)
    val isMainSessionAuthenticated: StateFlow<Boolean> = _isMainSessionAuthenticated.asStateFlow()

    private val _lockEpoch = MutableStateFlow(0)
    val lockEpoch: StateFlow<Int> = _lockEpoch.asStateFlow()

    /** Map of packageName -> wall-clock expiryMs for active manual 5-minute temporary unlocks. */
    private val _tempUnlockedExpiryWallMs = MutableStateFlow<Map<String, Long>>(emptyMap())
    val tempUnlockedExpiryWallMs: StateFlow<Map<String, Long>> = _tempUnlockedExpiryWallMs.asStateFlow()

    fun authenticateMainSession() {
        _isMainSessionAuthenticated.value = true
    }

    fun lockMainSession() {
        _isMainSessionAuthenticated.value = false
    }

    fun restoreFromStore(context: Context, store: LockStore) {
        val loaded = store.loadActiveUnlocks()
        if (loaded.isEmpty()) return
        val currentBoot = store.getBootCount()
        val nowElapsed = elapsedRealtimeProvider()
        val nowWall = wallTimeProvider()

        unlockedSessions.clear()
        var droppedAny = false
        loaded.forEach { (pkg, session) ->
            if (isSessionValid(session, currentBoot, nowElapsed, nowWall)) {
                unlockedSessions[pkg] = session
            } else {
                droppedAny = true
            }
        }
        if (droppedAny) {
            persistSessions(store)
        }
        publishTempUnlocks()
    }

    fun isPackageTemporarilyUnlocked(
        packageName: String,
        relockDelayEnabled: Boolean
    ): Boolean {
        val timing = if (relockDelayEnabled) RelockTiming.THIRTY_SECONDS else RelockTiming.IMMEDIATELY
        return isPackageUnlocked(packageName = packageName, timing = timing, store = null)
    }

    fun isPackageUnlocked(
        packageName: String,
        timing: RelockTiming,
        store: LockStore?
    ): Boolean {
        val session = unlockedSessions[packageName] ?: return false
        val currentBoot = store?.getBootCount() ?: session.bootCount
        val nowElapsed = elapsedRealtimeProvider()
        val nowWall = wallTimeProvider()

        if (isSessionValid(session, currentBoot, nowElapsed, nowWall)) {
            // If user changed setting to IMMEDIATELY and this isn't a manual temp unlock,
            // allow active foreground visit or unexpired transient grace period.
            if (timing == RelockTiming.IMMEDIATELY &&
                !session.isManualTempUnlock &&
                !session.screenOffOnly &&
                session.expiryElapsedMs != Long.MAX_VALUE &&
                !hasTimeRemaining(session, currentBoot, nowElapsed, nowWall)
            ) {
                unlockedSessions.remove(packageName)
                store?.let { persistSessions(it) }
                publishTempUnlocks()
                return false
            }
            return true
        }

        unlockedSessions.remove(packageName)
        store?.let { persistSessions(it) }
        publishTempUnlocks()
        return false
    }

    fun markPackageUnlocked(
        packageName: String,
        relockDelayEnabled: Boolean
    ) {
        val timing = if (relockDelayEnabled) RelockTiming.THIRTY_SECONDS else RelockTiming.IMMEDIATELY
        markPackageUnlocked(packageName = packageName, timing = timing, store = null)
    }

    fun markPackageUnlocked(
        packageName: String,
        timing: RelockTiming,
        store: LockStore?
    ) {
        val bootCount = store?.getBootCount() ?: -1
        val nowElapsed = elapsedRealtimeProvider()
        val nowWall = wallTimeProvider()

        // Preserve any longer active manual temporary unlock (e.g. 5 min) if present.
        val existing = unlockedSessions[packageName]
        if (existing != null && existing.isManualTempUnlock && isSessionValid(existing, bootCount, nowElapsed, nowWall)) {
            activeUnlockedPackage = packageName
            currentForegroundPackage = packageName
            lastLockPromptTarget = null
            return
        }

        val session = when (timing) {
            RelockTiming.SCREEN_OFF_ONLY -> PersistedUnlockSession(
                packageName = packageName,
                expiryElapsedMs = Long.MAX_VALUE,
                expiryWallMs = Long.MAX_VALUE,
                bootCount = bootCount,
                screenOffOnly = true,
                isManualTempUnlock = false
            )
            // Stay unlocked unconditionally while user remains inside this package;
            // countdown starts ONLY when they truly leave to a different non-ignored app.
            RelockTiming.IMMEDIATELY,
            RelockTiming.THIRTY_SECONDS,
            RelockTiming.ONE_MINUTE,
            RelockTiming.FIVE_MINUTES -> PersistedUnlockSession(
                packageName = packageName,
                expiryElapsedMs = Long.MAX_VALUE,
                expiryWallMs = Long.MAX_VALUE,
                bootCount = bootCount,
                screenOffOnly = false,
                isManualTempUnlock = false
            )
        }

        unlockedSessions[packageName] = session
        activeUnlockedPackage = packageName
        currentForegroundPackage = packageName
        lastLockPromptTarget = null
        store?.let { persistSessions(it) }
        publishTempUnlocks()
    }

    fun markTemporarilyUnlockedForFiveMinutes(packageName: String, store: LockStore) {
        if (packageName.isBlank()) return
        val bootCount = store.getBootCount()
        val nowElapsed = elapsedRealtimeProvider()
        val nowWall = wallTimeProvider()
        unlockedSessions[packageName] = PersistedUnlockSession(
            packageName = packageName,
            expiryElapsedMs = nowElapsed + TEMP_UNLOCK_FIVE_MIN_MS,
            expiryWallMs = nowWall + TEMP_UNLOCK_FIVE_MIN_MS,
            bootCount = bootCount,
            screenOffOnly = false,
            isManualTempUnlock = true
        )
        lastLockPromptTarget = null
        persistSessions(store)
        publishTempUnlocks()
    }

    fun relockPackage(packageName: String, store: LockStore) {
        unlockedSessions.remove(packageName)
        if (activeUnlockedPackage == packageName) {
            activeUnlockedPackage = null
        }
        if (lastLockPromptTarget == packageName) {
            lastLockPromptTarget = null
        }
        persistSessions(store)
        publishTempUnlocks()
    }

    fun onForegroundPackageChanged(
        context: Context,
        newPackage: String,
        store: LockStore,
        ignoredPackages: Set<String>
    ) {
        if (newPackage.isBlank()) return
        val ourPackage = context.packageName
        if (newPackage == ourPackage) return
        if (ignoredPackages.contains(newPackage)) return
        if (isTransientSystemPackage(newPackage)) return

        val settings = store.settings.value
        val nowElapsed = elapsedRealtimeProvider()
        val nowWall = wallTimeProvider()
        val bootCount = store.getBootCount()

        // ROOT-CAUSE FIX: Once a package is active/unlocked, ignore ALL internal
        // activity/window/screen changes within that exact same package!
        val previousUnlocked = activeUnlockedPackage
        if (previousUnlocked != null && newPackage == previousUnlocked) {
            currentForegroundPackage = newPackage
            val activeTiming = store.effectiveRelockTiming(newPackage)
            if (isPackageUnlocked(newPackage, activeTiming, store)) {
                return
            }
        }

        val previousForeground = currentForegroundPackage
        currentForegroundPackage = newPackage

        val newPackageTiming = store.effectiveRelockTiming(newPackage)

        // Ignore duplicate events for an already-unlocked foreground app
        if (newPackage == previousForeground && isPackageUnlocked(newPackage, newPackageTiming, store)) {
            activeUnlockedPackage = newPackage
            return
        }

        // User truly left a previously active unlocked app -> stop unlock song and
        // start the configured grace countdown (never clear immediately on <2s flicker).
        if (previousUnlocked != null && newPackage != previousUnlocked) {
            UnlockSoundPlayer.stop(context)
            val prevSession = unlockedSessions[previousUnlocked]
            val prevTiming = store.effectiveRelockTiming(previousUnlocked)
            if (prevSession != null) {
                val leaveGraceMs = when {
                    prevSession.screenOffOnly || prevTiming == RelockTiming.SCREEN_OFF_ONLY -> Long.MAX_VALUE
                    prevSession.isManualTempUnlock -> -1L // Keep existing manual 5-min expiry intact
                    prevTiming == RelockTiming.IMMEDIATELY -> TRANSIENT_LEAVE_GRACE_MS
                    else -> prevTiming.durationMs
                }
                if (leaveGraceMs == Long.MAX_VALUE) {
                    unlockedSessions[previousUnlocked] = prevSession.copy(screenOffOnly = true)
                } else if (leaveGraceMs > 0L) {
                    unlockedSessions[previousUnlocked] = PersistedUnlockSession(
                        packageName = previousUnlocked,
                        expiryElapsedMs = nowElapsed + leaveGraceMs,
                        expiryWallMs = nowWall + leaveGraceMs,
                        bootCount = bootCount,
                        screenOffOnly = false,
                        isManualTempUnlock = false
                    )
                }
                persistSessions(store)
                publishTempUnlocks()
            }
            activeUnlockedPackage = null
        }

        if (!settings.isPinSet) return
        if (!store.isAppEffectivelyLocked(newPackage, nowWall)) {
            // Leaving locked app to an unlocked app -> clear prompt debounce target
            if (lastLockPromptTarget != null && lastLockPromptTarget != newPackage) {
                lastLockPromptTarget = null
            }
            return
        }

        // If target app is still within its unlock session / grace period, keep it open
        // and mark it active again without prompting!
        if (isPackageUnlocked(newPackage, newPackageTiming, store)) {
            activeUnlockedPackage = newPackage
            val currentSession = unlockedSessions[newPackage]
            if (currentSession != null && !currentSession.isManualTempUnlock && !currentSession.screenOffOnly) {
                unlockedSessions[newPackage] = currentSession.copy(
                    expiryElapsedMs = Long.MAX_VALUE,
                    expiryWallMs = Long.MAX_VALUE
                )
                persistSessions(store)
            }
            lastLockPromptTarget = null
            return
        }

        // Avoid re-launching or looping while LockScreenActivity or BiometricPrompt is already showing for it
        if (isLockScreenVisible && visibleLockTargetPackage == newPackage) {
            return
        }
        if (isBiometricPromptActive && lastLockPromptTarget == newPackage) {
            return
        }

        // Debounce rapid duplicate events for the same locked package
        if (newPackage == lastLockPromptTarget && (nowElapsed - lastPromptAtElapsedMs) < PROMPT_DEBOUNCE_MS) {
            return
        }
        lastLockPromptTarget = newPackage
        lastPromptAtElapsedMs = nowElapsed

        launchLockScreen(context, newPackage)
    }

    fun onScreenOff(context: Context) {
        val store = runCatching { LockStore.getInstance(context) }.getOrNull()
        clearAllUnlocksAndStopAudio(context, store)
        lockMainSession()
        isAwaitingExternalSystemFlow = false
        isBiometricPromptActive = false
    }

    fun lockAllNow(context: Context) {
        val store = LockStore.getInstance(context)
        val fg = currentForegroundPackage
        clearAllUnlocksAndStopAudio(context, store)
        lockMainSession()
        _lockEpoch.value += 1

        if (store.settings.value.isPinSet &&
            fg != null &&
            fg != context.packageName &&
            store.isAppEffectivelyLocked(fg, wallTimeProvider())
        ) {
            lastLockPromptTarget = fg
            lastPromptAtElapsedMs = elapsedRealtimeProvider()
            launchLockScreen(context, fg)
        }
    }

    fun clearAllUnlocksAndStopAudio(context: Context, store: LockStore? = null) {
        unlockedSessions.clear()
        activeUnlockedPackage = null
        lastLockPromptTarget = null
        store?.clearPersistedUnlocks()
        publishTempUnlocks()
        UnlockSoundPlayer.stop(context)
    }

    fun launchLockScreen(context: Context, targetPackage: String) {
        val intent = Intent(context, LockScreenActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            putExtra(LockScreenActivity.EXTRA_TARGET_PACKAGE, targetPackage)
        }
        runCatching { context.startActivity(intent) }
    }

    /**
     * Recognizes transient Android & Samsung system overlays/dialogs/pickers/permission
     * prompts that frequently appear ON TOP of apps like Instagram without the user leaving.
     */
    fun isTransientSystemPackage(packageName: String): Boolean {
        val pkg = packageName.lowercase()
        return pkg == "android" ||
            pkg == "com.android.systemui" ||
            pkg == "com.android.permissioncontroller" ||
            pkg == "com.google.android.permissioncontroller" ||
            pkg == "com.android.intentresolver" ||
            pkg == "com.google.android.gms" ||
            pkg == "com.google.android.gsf" ||
            pkg == "com.google.android.providers.media.module" ||
            pkg == "com.android.providers.media.module" ||
            pkg == "com.android.providers.media" ||
            pkg == "com.android.documentsui" ||
            pkg == "com.google.android.documentsui" ||
            pkg == "com.android.credentialmanager" ||
            pkg == "com.google.android.autofill" ||
            pkg == "com.samsung.android.biometrics.app.setting" ||
            pkg == "com.samsung.android.app.smartcapture" ||
            pkg == "com.samsung.android.app.sharelive" ||
            pkg == "com.samsung.android.app.cocktailbarservice" ||
            pkg == "com.samsung.android.app.clipboardedge" ||
            pkg == "com.samsung.android.honeyboard" ||
            pkg == "com.samsung.android.incallui" ||
            pkg == "com.android.incallui" ||
            pkg == "com.google.android.inputmethod.latin" ||
            pkg.contains("permissioncontroller") ||
            pkg.contains("inputmethod") ||
            pkg.contains("honeyboard") ||
            pkg.contains("biometric") ||
            pkg.contains("autofill") ||
            pkg.contains("credentialmanager") ||
            pkg.contains("cocktailbar") ||
            pkg.contains("clipboardedge")
    }

    private fun isSessionValid(
        session: PersistedUnlockSession,
        currentBootCount: Int,
        nowElapsedMs: Long,
        nowWallMs: Long
    ): Boolean {
        if (session.screenOffOnly) return true
        if (session.expiryElapsedMs == Long.MAX_VALUE) return true
        return hasTimeRemaining(session, currentBootCount, nowElapsedMs, nowWallMs)
    }

    private fun hasTimeRemaining(
        session: PersistedUnlockSession,
        currentBootCount: Int,
        nowElapsedMs: Long,
        nowWallMs: Long
    ): Boolean {
        return if (session.bootCount != -1 && currentBootCount != -1 && session.bootCount == currentBootCount) {
            nowElapsedMs < session.expiryElapsedMs
        } else {
            nowWallMs < session.expiryWallMs
        }
    }

    private fun persistSessions(store: LockStore) {
        store.saveActiveUnlocks(unlockedSessions.toMap())
    }

    private fun publishTempUnlocks() {
        val nowWall = wallTimeProvider()
        val activeTemp = unlockedSessions.values
            .filter { it.isManualTempUnlock && it.expiryWallMs > nowWall }
            .associate { it.packageName to it.expiryWallMs }
        _tempUnlockedExpiryWallMs.value = activeTemp
    }

    /** Clears in-memory state cleanly for unit tests. */
    internal fun resetForTests() {
        unlockedSessions.clear()
        currentForegroundPackage = null
        activeUnlockedPackage = null
        lastLockPromptTarget = null
        lastPromptAtElapsedMs = 0L
        isAwaitingExternalSystemFlow = false
        isBiometricPromptActive = false
        isLockScreenVisible = false
        visibleLockTargetPackage = null
        _isMainSessionAuthenticated.value = false
        _tempUnlockedExpiryWallMs.value = emptyMap()
        elapsedRealtimeProvider = { SystemClock.elapsedRealtime() }
        wallTimeProvider = { System.currentTimeMillis() }
    }
}
