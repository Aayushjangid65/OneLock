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
 * Coordinates active unlock windows, screen-off relocking, Quick Settings "Lock now",
 * in-app settings authentication, and stopping unlock song playback on app exit.
 */
object LockStateManager {
    const val RELOCK_DELAY_MS = 30_000L

    private val unlockedUntilElapsedMs = ConcurrentHashMap<String, Long>()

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

    private val _isMainSessionAuthenticated = MutableStateFlow(false)
    val isMainSessionAuthenticated: StateFlow<Boolean> = _isMainSessionAuthenticated.asStateFlow()

    private val _lockEpoch = MutableStateFlow(0)
    val lockEpoch: StateFlow<Int> = _lockEpoch.asStateFlow()

    fun authenticateMainSession() {
        _isMainSessionAuthenticated.value = true
    }

    fun lockMainSession() {
        _isMainSessionAuthenticated.value = false
    }

    fun isPackageTemporarilyUnlocked(packageName: String, relockDelayEnabled: Boolean): Boolean {
        val expiry = unlockedUntilElapsedMs[packageName] ?: return false
        val now = SystemClock.elapsedRealtime()
        if (expiry == Long.MAX_VALUE) {
            // Unlocked for current foreground visit only (delay OFF)
            return true
        }
        return if (relockDelayEnabled && now < expiry) {
            true
        } else {
            unlockedUntilElapsedMs.remove(packageName)
            false
        }
    }

    fun markPackageUnlocked(packageName: String, relockDelayEnabled: Boolean) {
        val expiry = if (relockDelayEnabled) {
            SystemClock.elapsedRealtime() + RELOCK_DELAY_MS
        } else {
            Long.MAX_VALUE
        }
        unlockedUntilElapsedMs[packageName] = expiry
        activeUnlockedPackage = packageName
        lastLockPromptTarget = null
    }

    fun onForegroundPackageChanged(
        context: Context,
        newPackage: String,
        store: LockStore,
        ignoredPackages: Set<String>
    ) {
        val ourPackage = context.packageName
        if (newPackage == ourPackage) return
        if (ignoredPackages.contains(newPackage)) return

        val previousForeground = currentForegroundPackage
        currentForegroundPackage = newPackage

        val settings = store.settings.value

        // User left a previously active unlocked app -> stop unlock song immediately
        val previousUnlocked = activeUnlockedPackage
        if (previousUnlocked != null && newPackage != previousUnlocked) {
            UnlockSoundPlayer.stop(context)
            if (!settings.relockDelay30sEnabled) {
                unlockedUntilElapsedMs.remove(previousUnlocked)
            } else {
                // Start the 30-second countdown from when the user leaves the app
                unlockedUntilElapsedMs[previousUnlocked] = SystemClock.elapsedRealtime() + RELOCK_DELAY_MS
            }
            activeUnlockedPackage = null
        }

        // Also ensure previous locked app is relocked cleanly if delay is off
        if (previousForeground != null && previousForeground != newPackage && !settings.relockDelay30sEnabled) {
            if (store.isAppLocked(previousForeground)) {
                unlockedUntilElapsedMs.remove(previousForeground)
            }
        }

        if (!settings.isPinSet) return
        if (!store.isAppLocked(newPackage)) return

        if (isPackageTemporarilyUnlocked(newPackage, settings.relockDelay30sEnabled)) {
            activeUnlockedPackage = newPackage
            return
        }

        // Only debounce rapid duplicate window events for the exact same package without leaving it
        val now = SystemClock.elapsedRealtime()
        if (newPackage != lastLockPromptTarget) {
            lastLockPromptTarget = null
        } else if ((now - lastPromptAtElapsedMs) < 550L) {
            return
        }
        lastLockPromptTarget = newPackage
        lastPromptAtElapsedMs = now

        launchLockScreen(context, newPackage)
    }

    fun onScreenOff(context: Context) {
        clearAllUnlocksAndStopAudio(context)
        lockMainSession()
        isAwaitingExternalSystemFlow = false
    }

    fun lockAllNow(context: Context) {
        val store = LockStore.getInstance(context)
        val fg = currentForegroundPackage
        clearAllUnlocksAndStopAudio(context)
        lockMainSession()
        _lockEpoch.value += 1

        if (store.settings.value.isPinSet && fg != null && store.isAppLocked(fg)) {
            lastLockPromptTarget = fg
            lastPromptAtElapsedMs = SystemClock.elapsedRealtime()
            launchLockScreen(context, fg)
        }
    }

    fun clearAllUnlocksAndStopAudio(context: Context) {
        unlockedUntilElapsedMs.clear()
        activeUnlockedPackage = null
        lastLockPromptTarget = null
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
}
