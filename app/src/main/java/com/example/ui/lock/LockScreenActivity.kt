package com.example.ui.lock

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.fragment.app.FragmentActivity
import com.example.R
import com.example.core.BiometricHelper
import com.example.core.BiometricStatus
import com.example.core.DeviceSettingsHelper
import com.example.core.EffectiveLockReason
import com.example.core.InstalledAppsRepository
import com.example.core.LockSchedule
import com.example.core.LockStateManager
import com.example.core.LockStore
import com.example.core.UnlockSoundPlayer
import com.example.ui.screens.LockGateContent
import com.example.ui.theme.AjLockTheme

/**
 * Full-screen lock overlay launched by AppLockAccessibilityService or LockNowTileService.
 * Pressing Back always sends the user straight to the home screen without unlocking.
 */
class LockScreenActivity : FragmentActivity() {

    private lateinit var store: LockStore
    private var targetPackageState = mutableStateOf("")
    private var scrambleSeedState = mutableIntStateOf(1)
    private var biometricAutoPromptedForPkg: String? = null
    private var unlockedSuccessfully = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        store = LockStore.getInstance(this)
        applyFlagSecure(store.settings.value.flagSecureEnabled)
        targetPackageState.value = intent.getStringExtra(EXTRA_TARGET_PACKAGE).orEmpty()
        scrambleSeedState.intValue = (System.nanoTime() and 0x7FFFFFFF).toInt()
        LockStateManager.isLockScreenVisible = true
        LockStateManager.visibleLockTargetPackage = targetPackageState.value.ifBlank { null }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                DeviceSettingsHelper.goHome(this@LockScreenActivity)
                finish()
            }
        })

        setContent {
            val settings by store.settings.collectAsState()
            val targetPkg by targetPackageState
            val scrambleSeed by scrambleSeedState

            LaunchedEffect(settings.flagSecureEnabled) {
                applyFlagSecure(settings.flagSecureEnabled)
            }

            val realAppName = remember(targetPkg) {
                if (targetPkg.isNotBlank()) InstalledAppsRepository.getAppLabel(this, targetPkg) else getString(R.string.app_name)
            }
            val hideName = settings.hideAppNameOnLockScreenEnabled && targetPkg.isNotBlank()
            val displayAppName = if (hideName) "Protected app" else realAppName
            var appIcon by remember(targetPkg) { mutableStateOf<ImageBitmap?>(null) }

            LaunchedEffect(targetPkg, hideName) {
                appIcon = if (targetPkg.isNotBlank() && !hideName) {
                    InstalledAppsRepository.getAppIcon(this@LockScreenActivity, targetPkg)
                } else null
            }

            val scheduleNote = remember(targetPkg, settings.schedules, settings.lockedPackages) {
                if (targetPkg.isBlank()) {
                    null
                } else {
                    val status = store.effectiveLockStatus(targetPkg)
                    if (status.reason == EffectiveLockReason.SCHEDULE_LOCK && status.activeScheduleName != null) {
                        val until = status.activeScheduleEndMinute?.let {
                            " · until ${LockSchedule.formatMinuteOfDay(it)}"
                        }.orEmpty()
                        "Locked by ${status.activeScheduleName}$until"
                    } else {
                        null
                    }
                }
            }

            val strongOnly = settings.strongBiometricOnlyEnabled
            val canUseFingerprint = settings.biometricEnabled &&
                BiometricHelper.getStatus(this, strongOnly = strongOnly) == BiometricStatus.AVAILABLE

            LaunchedEffect(targetPkg, canUseFingerprint, settings.mindfulPauseEnabled, strongOnly) {
                if (canUseFingerprint &&
                    !settings.mindfulPauseEnabled &&
                    targetPkg.isNotBlank() &&
                    biometricAutoPromptedForPkg != targetPkg
                ) {
                    if (store.getRemainingCooldownMs() <= 0L) {
                        biometricAutoPromptedForPkg = targetPkg
                        promptFingerprint(displayAppName, targetPkg, strongOnly)
                    }
                }
            }

            AjLockTheme(themeMode = settings.themeMode) {
                LockGateContent(
                    appName = displayAppName,
                    appIcon = appIcon,
                    subtitle = when {
                        canUseFingerprint && strongOnly -> "Use fingerprint or enter your PIN"
                        canUseFingerprint -> "Use fingerprint, face, or PIN"
                        else -> "Enter your PIN to unlock"
                    },
                    showFingerprint = canUseFingerprint,
                    store = store,
                    lockScreenStyle = settings.lockScreenStyle,
                    customMessage = settings.lockScreenMessage,
                    scheduleNote = scheduleNote,
                    logAppLabel = realAppName,
                    scrambledKeypad = settings.scrambledKeypadEnabled,
                    scrambleSeed = scrambleSeed,
                    keypadAlignment = settings.keypadAlignment,
                    mindfulPauseEnabled = settings.mindfulPauseEnabled,
                    keypadHapticsEnabled = settings.keypadHapticsEnabled,
                    showDateAndBattery = settings.showLockBatteryDateEnabled,
                    bigClockEnabled = settings.bigClockEnabled,
                    strongBiometricOnly = strongOnly,
                    onMindfulPauseFinished = {
                        if (canUseFingerprint &&
                            targetPkg.isNotBlank() &&
                            biometricAutoPromptedForPkg != targetPkg &&
                            store.getRemainingCooldownMs() <= 0L
                        ) {
                            biometricAutoPromptedForPkg = targetPkg
                            promptFingerprint(displayAppName, targetPkg, strongOnly)
                        }
                    },
                    onUnlocked = {
                        completeUnlock(targetPkg)
                    },
                    onRequestFingerprint = {
                        promptFingerprint(displayAppName, targetPkg, strongOnly)
                    },
                    onCancel = {
                        DeviceSettingsHelper.goHome(this@LockScreenActivity)
                        finish()
                    },
                    cancelLabel = "Home"
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val newPkg = intent.getStringExtra(EXTRA_TARGET_PACKAGE).orEmpty()
        if (newPkg.isNotBlank() && (newPkg != targetPackageState.value || unlockedSuccessfully)) {
            biometricAutoPromptedForPkg = null
            unlockedSuccessfully = false
            targetPackageState.value = newPkg
            scrambleSeedState.intValue += 1
        }
        LockStateManager.isLockScreenVisible = true
        LockStateManager.visibleLockTargetPackage = targetPackageState.value.ifBlank { null }
    }

    override fun onResume() {
        super.onResume()
        LockStateManager.isLockScreenVisible = true
        LockStateManager.visibleLockTargetPackage = targetPackageState.value.ifBlank { null }
    }

    override fun onStop() {
        super.onStop()
        // Never kill the lock screen while the system BiometricPrompt overlay is active
        if (!unlockedSuccessfully && !isChangingConfigurations && !LockStateManager.isBiometricPromptActive) {
            finish()
        }
    }

    override fun onDestroy() {
        if (LockStateManager.visibleLockTargetPackage == targetPackageState.value) {
            LockStateManager.isLockScreenVisible = false
            LockStateManager.visibleLockTargetPackage = null
        }
        super.onDestroy()
    }

    private fun applyFlagSecure(enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun promptFingerprint(appName: String, targetPkg: String, strongOnly: Boolean) {
        if (store.getRemainingCooldownMs() > 0L) return
        BiometricHelper.showPrompt(
            activity = this,
            title = getString(R.string.biometric_title, appName),
            subtitle = if (strongOnly) {
                "Touch the fingerprint sensor to continue"
            } else {
                getString(R.string.biometric_subtitle)
            },
            negativeButtonText = getString(R.string.biometric_negative),
            strongOnly = strongOnly,
            onSuccess = {
                store.resetFailedAttempts()
                completeUnlock(targetPkg)
            }
        )
    }

    private fun completeUnlock(targetPkg: String) {
        unlockedSuccessfully = true
        LockStateManager.isLockScreenVisible = false
        LockStateManager.visibleLockTargetPackage = null
        val settings = store.settings.value
        if (targetPkg.isNotBlank()) {
            LockStateManager.markPackageUnlocked(targetPkg, store.effectiveRelockTiming(targetPkg), store)
        }
        if (settings.unlockSongEnabled && !settings.unlockSongUri.isNullOrBlank()) {
            UnlockSoundPlayer.playIfAllowed(
                context = this,
                uriString = settings.unlockSongUri,
                durationSeconds = settings.unlockSongDurationSeconds,
                enabled = true,
                volumePercent = settings.unlockSongVolumePercent,
                randomStart = settings.randomSongClipEnabled
            )
        }
        finish()
    }

    companion object {
        const val EXTRA_TARGET_PACKAGE = "extra_target_package"
    }
}
