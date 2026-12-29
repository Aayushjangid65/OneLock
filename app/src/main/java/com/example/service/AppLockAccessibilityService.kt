package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import com.example.core.DeviceSettingsHelper
import com.example.core.LockStateManager
import com.example.core.LockStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Watches only window package transitions (never screen text or passwords) to detect
 * when a locked app opens, always relocks immediately when the screen turns off, and
 * optionally relocks when the phone is placed face-down.
 */
class AppLockAccessibilityService : AccessibilityService(), SensorEventListener {

    private lateinit var store: LockStore
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var settingsWatchJob: Job? = null

    private var screenStateReceiver: BroadcastReceiver? = null
    private var ignoredPackages: Set<String> = DEFAULT_IGNORED_PACKAGES

    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var isSensorRegistered = false
    private var isScreenInteractive = true
    private var faceDownStartMs = 0L
    private var lastFlipLockAtMs = 0L
    private var lastShakeAtMs = 0L
    private var shakeCount = 0
    private var lastShakeLockAtMs = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        store = LockStore.getInstance(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        isScreenInteractive = (getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive ?: true

        refreshIgnoredPackages()
        LockStateManager.restoreFromStore(this, store)
        registerScreenStateReceiver()
        observeFlipToLockSetting()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg.isBlank()) return

        // Guard against missed ACTION_SCREEN_OFF broadcasts during service restart
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm != null && !pm.isInteractive) {
            isScreenInteractive = false
            return
        }
        isScreenInteractive = true

        // Ignore transient overlays, toasts, popups, IMEs, biometric sheets, share sheets
        val className = event.className?.toString().orEmpty()
        if (isTransientWindowClass(className)) return

        LockStateManager.onForegroundPackageChanged(
            context = this,
            newPackage = pkg,
            store = store,
            ignoredPackages = ignoredPackages
        )
    }

    override fun onInterrupt() {
        // No continuous feedback to interrupt.
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val currentSettings = store.settings.value
        if (!currentSettings.isPinSet) return

        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val now = SystemClock.elapsedRealtime()

        // 1) Flip face-down to lock
        if (currentSettings.flipToLockEnabled) {
            val isFaceDown = z < -8.0f && abs(x) < 4.8f && abs(y) < 4.8f
            if (isFaceDown) {
                if (faceDownStartMs == 0L) {
                    faceDownStartMs = now
                } else if ((now - faceDownStartMs) >= FACE_DOWN_HOLD_MS &&
                    (now - lastFlipLockAtMs) >= FLIP_LOCK_COOLDOWN_MS
                ) {
                    faceDownStartMs = 0L
                    lastFlipLockAtMs = now
                    DeviceSettingsHelper.vibrateLight(this, errorPattern = false)
                    LockStateManager.lockAllNow(this)
                    return
                }
            } else {
                faceDownStartMs = 0L
            }
        }

        // 2) Deliberate shake to lock (two quick peaks within 650ms)
        if (currentSettings.shakeToLockEnabled) {
            val gForce = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH
            if (gForce > SHAKE_G_THRESHOLD) {
                if (now - lastShakeAtMs > SHAKE_RESET_WINDOW_MS) {
                    shakeCount = 1
                } else {
                    shakeCount += 1
                }
                lastShakeAtMs = now
                if (shakeCount >= 2 && (now - lastShakeLockAtMs) >= SHAKE_LOCK_COOLDOWN_MS) {
                    shakeCount = 0
                    lastShakeLockAtMs = now
                    DeviceSettingsHelper.vibrateLight(this, errorPattern = false)
                    LockStateManager.lockAllNow(this)
                }
            } else if (now - lastShakeAtMs > SHAKE_RESET_WINDOW_MS) {
                shakeCount = 0
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Not needed for face-down orientation check.
    }

    override fun onDestroy() {
        unregisterFlipSensor()
        settingsWatchJob?.cancel()
        serviceScope.cancel()
        screenStateReceiver?.let {
            runCatching { unregisterReceiver(it) }
            screenStateReceiver = null
        }
        super.onDestroy()
    }

    private fun observeFlipToLockSetting() {
        settingsWatchJob?.cancel()
        settingsWatchJob = serviceScope.launch {
            store.settings
                .map { (it.flipToLockEnabled || it.shakeToLockEnabled) && it.isPinSet }
                .distinctUntilChanged()
                .collect { updateFlipSensorRegistration() }
        }
    }

    private fun updateFlipSensorRegistration() {
        val s = store.settings.value
        val shouldListen = (s.flipToLockEnabled || s.shakeToLockEnabled) &&
            s.isPinSet &&
            isScreenInteractive &&
            accelerometer != null

        if (shouldListen && !isSensorRegistered) {
            val sm = sensorManager ?: return
            val accel = accelerometer ?: return
            runCatching {
                sm.registerListener(this, accel, SensorManager.SENSOR_DELAY_NORMAL)
                isSensorRegistered = true
            }
        } else if (!shouldListen && isSensorRegistered) {
            unregisterFlipSensor()
        }
    }

    private fun unregisterFlipSensor() {
        if (isSensorRegistered) {
            runCatching { sensorManager?.unregisterListener(this) }
            isSensorRegistered = false
        }
        faceDownStartMs = 0L
        shakeCount = 0
        lastShakeAtMs = 0L
    }

    private fun refreshIgnoredPackages() {
        val imePackages = runCatching {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.enabledInputMethodList.mapNotNull { it.packageName }.toSet()
        }.getOrDefault(emptySet())
        ignoredPackages = DEFAULT_IGNORED_PACKAGES + imePackages
    }

    private fun registerScreenStateReceiver() {
        if (screenStateReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        isScreenInteractive = false
                        unregisterFlipSensor()
                        LockStateManager.onScreenOff(this@AppLockAccessibilityService)
                    }
                    Intent.ACTION_SCREEN_ON -> {
                        isScreenInteractive = true
                        updateFlipSensorRegistration()
                    }
                    Intent.ACTION_POWER_CONNECTED -> {
                        if (store.settings.value.lockOnChargingEnabled && store.settings.value.isPinSet) {
                            LockStateManager.lockAllNow(this@AppLockAccessibilityService)
                        }
                    }
                    Intent.ACTION_INPUT_METHOD_CHANGED -> {
                        refreshIgnoredPackages()
                    }
                    PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> {
                        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                        if (pm?.isPowerSaveMode == true &&
                            store.settings.value.lockOnPowerSaveEnabled &&
                            store.settings.value.isPinSet
                        ) {
                            LockStateManager.lockAllNow(this@AppLockAccessibilityService)
                        }
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_INPUT_METHOD_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(receiver, filter)
            }
            screenStateReceiver = receiver
        }
    }

    companion object {
        private const val FACE_DOWN_HOLD_MS = 650L
        private const val FLIP_LOCK_COOLDOWN_MS = 2_500L
        private const val SHAKE_G_THRESHOLD = 2.35f
        private const val SHAKE_RESET_WINDOW_MS = 650L
        private const val SHAKE_LOCK_COOLDOWN_MS = 2_500L

        private fun isTransientWindowClass(className: String): Boolean {
            if (className.isBlank()) return false
            val cls = className.lowercase()
            return cls.contains("toast") ||
                cls.contains("popupwindow") ||
                cls.contains("softinputwindow") ||
                cls.contains("inputmethod") ||
                cls.contains("biometricprompt") ||
                cls.contains("credentialmanager") ||
                cls.contains("autofill") ||
                cls.contains("edgepanel") ||
                cls.contains("volumeui") ||
                cls.contains("notificationpanel") ||
                cls.contains("statusbartop")
        }

        private val DEFAULT_IGNORED_PACKAGES = setOf(
            "com.android.systemui",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.android.intentresolver",
            "com.google.android.gms",
            "com.google.android.providers.media.module",
            "com.android.providers.media.module",
            "com.android.providers.media",
            "com.android.documentsui",
            "com.google.android.documentsui",
            "com.samsung.android.honeyboard",
            "com.samsung.android.app.smartcapture",
            "com.samsung.android.app.sharelive",
            "com.samsung.android.app.cocktailbarservice",
            "com.samsung.android.app.clipboardedge",
            "com.samsung.android.biometrics.app.setting",
            "com.samsung.android.incallui",
            "com.android.incallui",
            "com.google.android.inputmethod.latin",
            "android"
        )
    }
}
