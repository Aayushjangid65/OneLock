package com.example

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.core.BackupDecryptResult
import com.example.core.BackupManager
import com.example.core.BiometricHelper
import com.example.core.BiometricStatus
import com.example.core.DeviceSettingsHelper
import com.example.core.InstalledApp
import com.example.core.InstalledAppsRepository
import com.example.core.LockStateManager
import com.example.core.LockStore
import com.example.core.RestoredBackupData
import com.example.core.UnlockSoundPlayer
import com.example.ui.screens.AppsScreen
import com.example.ui.screens.ConfirmRestoreBackupDialog
import com.example.ui.screens.ExportBackupPassphraseDialog
import com.example.ui.screens.GuideScreen
import com.example.ui.screens.ImportBackupPassphraseDialog
import com.example.ui.screens.LockGateContent
import com.example.ui.screens.PinSetupScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AjLockTheme
import com.example.ui.theme.LocalAjColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    APPS("Apps", Icons.Rounded.Apps, Icons.Outlined.Apps, "nav_tab_apps"),
    SETTINGS("Settings", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_tab_settings"),
    GUIDE("Guide", Icons.AutoMirrored.Rounded.MenuBook, Icons.AutoMirrored.Outlined.MenuBook, "nav_tab_guide")
}

private enum class MainFlowState {
    NORMAL,
    REAUTH_FOR_CHANGE_PIN,
    CHANGE_PIN,
    PREVIEW_LOCK_SCREEN
}

private val UNINSTALL_GUARD_PACKAGES = setOf(
    "com.android.settings",
    "com.android.vending",
    "com.sec.android.app.myfiles",
    "com.sec.android.app.samsungapps"
)

private val SAMSUNG_PRIVACY_GUARD_PACKAGES = setOf(
    "com.sec.android.gallery3d",
    "com.google.android.apps.photos",
    "com.sec.android.app.myfiles",
    "com.samsung.android.app.notes",
    "com.samsung.android.spay",
    "com.samsung.android.samsungpass",
    "com.samsung.android.app.wallet",
    "com.android.settings",
    "com.sec.android.app.samsungapps",
    "com.android.vending"
)

private val ESSENTIAL_APP_PACKAGES = setOf(
    "com.samsung.android.dialer",
    "com.google.android.dialer",
    "com.android.phone",
    "com.samsung.android.messaging",
    "com.google.android.apps.messaging",
    "com.sec.android.app.camera",
    "com.google.android.GoogleCamera",
    "com.google.android.apps.maps",
    "com.sec.android.app.clockpackage",
    "com.google.android.deskclock",
    "com.samsung.android.app.contacts",
    "com.google.android.contacts"
)

class MainActivity : FragmentActivity() {

    private lateinit var store: LockStore
    private var resumeTick = mutableIntStateOf(0)
    private var scrambleSeed = mutableIntStateOf(1)
    private var hasAutoPromptedBiometric = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        store = LockStore.getInstance(this)
        LockStateManager.restoreFromStore(this, store)
        applyFlagSecure(store.settings.value.flagSecureEnabled)
        scrambleSeed.intValue = (System.nanoTime() and 0x7FFFFFFF).toInt()

        setContent {
            val settings by store.settings.collectAsState()
            val attemptLogs by store.attemptLogs.collectAsState()
            val profiles by store.profiles.collectAsState()
            val tempUnlockedExpiryWallMs by LockStateManager.tempUnlockedExpiryWallMs.collectAsState()
            val isAuthenticated by LockStateManager.isMainSessionAuthenticated.collectAsState()
            val lockEpoch by LockStateManager.lockEpoch.collectAsState()
            val isPlayingPreview by UnlockSoundPlayer.isPlaying.collectAsState()
            val currentResumeTick by resumeTick
            val currentScrambleSeed by scrambleSeed

            LaunchedEffect(settings.flagSecureEnabled) {
                applyFlagSecure(settings.flagSecureEnabled)
            }

            var installedApps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
            var isLoadingApps by remember { mutableStateOf(true) }
            var currentTab by remember { mutableStateOf(MainTab.APPS) }
            var flowState by remember { mutableStateOf(MainFlowState.NORMAL) }
            var songFeedbackMessage by remember { mutableStateOf<String?>(null) }
            var biometricTestMessage by remember { mutableStateOf<String?>(null) }
            var showExportPassphraseDialog by remember { mutableStateOf(false) }
            var pendingExportPassphrase by remember { mutableStateOf<String?>(null) }
            var pendingImportBytes by remember { mutableStateOf<ByteArray?>(null) }
            var importErrorMessage by remember { mutableStateOf<String?>(null) }
            var pendingRestoreData by remember { mutableStateOf<RestoredBackupData?>(null) }

            val snackbarHostState = remember { SnackbarHostState() }
            val scope = rememberCoroutineScope()

            val accessibilityEnabled = remember(currentResumeTick) {
                DeviceSettingsHelper.isAccessibilityServiceEnabled(this)
            }
            val batteryUnrestricted = remember(currentResumeTick) {
                DeviceSettingsHelper.isIgnoringBatteryOptimizations(this)
            }
            val biometricCapabilities = remember(currentResumeTick) {
                BiometricHelper.getCapabilities(this)
            }
            val biometricStatus = biometricCapabilities.statusFor(settings.strongBiometricOnlyEnabled)

            LaunchedEffect(lockEpoch) {
                if (lockEpoch > 0) {
                    hasAutoPromptedBiometric = false
                    flowState = MainFlowState.NORMAL
                    scrambleSeed.intValue += 1
                }
            }

            LaunchedEffect(settings.isPinSet, isAuthenticated) {
                if (settings.isPinSet && isAuthenticated && installedApps.isEmpty()) {
                    isLoadingApps = true
                    installedApps = InstalledAppsRepository.loadLaunchableApps(this@MainActivity)
                    isLoadingApps = false
                }
            }

            val audioPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                LockStateManager.isAwaitingExternalSystemFlow = false
                if (uri != null) {
                    runCatching {
                        contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                    val displayName = DeviceSettingsHelper.queryDisplayName(this@MainActivity, uri)
                        ?: "Unlock song"
                    store.setUnlockSong(uri.toString(), displayName)
                    store.setUnlockSongEnabled(true)
                    songFeedbackMessage = null
                    scope.launch {
                        snackbarHostState.showSnackbar("Selected \"$displayName\"")
                    }
                }
            }

            val exportBackupLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/octet-stream")
            ) { uri ->
                LockStateManager.isAwaitingExternalSystemFlow = false
                val passphrase = pendingExportPassphrase
                pendingExportPassphrase = null
                if (uri == null || passphrase.isNullOrEmpty()) return@rememberLauncherForActivityResult
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            val bytes = BackupManager.exportEncrypted(
                                settings = store.settings.value,
                                profiles = store.profiles.value,
                                passphrase = passphrase,
                                selfPackageName = packageName
                            )
                            contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(bytes)
                                out.flush()
                            } ?: error("Could not open file for writing.")
                        }
                    }
                    snackbarHostState.showSnackbar(
                        if (result.isSuccess) {
                            "Encrypted backup saved offline."
                        } else {
                            "Could not save backup file."
                        }
                    )
                }
            }

            val importBackupLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                LockStateManager.isAwaitingExternalSystemFlow = false
                if (uri == null) return@rememberLauncherForActivityResult
                scope.launch {
                    val bytes = withContext(Dispatchers.IO) {
                        runCatching {
                            contentResolver.openInputStream(uri)?.use { input ->
                                val buffer = java.io.ByteArrayOutputStream()
                                val chunk = ByteArray(8192)
                                var total = 0
                                while (true) {
                                    val read = input.read(chunk)
                                    if (read <= 0) break
                                    total += read
                                    if (total > BackupManager.MAX_BACKUP_BYTES) {
                                        return@use null
                                    }
                                    buffer.write(chunk, 0, read)
                                }
                                buffer.toByteArray()
                            }
                        }.getOrNull()
                    }
                    if (bytes == null || bytes.isEmpty()) {
                        snackbarHostState.showSnackbar("Could not read backup file (or file is over 2 MB).")
                    } else {
                        importErrorMessage = null
                        pendingImportBytes = bytes
                    }
                }
            }

            val strongOnly = settings.strongBiometricOnlyEnabled
            val canUseBiometric = settings.biometricEnabled && biometricStatus == BiometricStatus.AVAILABLE
            LaunchedEffect(settings.isPinSet, isAuthenticated, canUseBiometric, settings.mindfulPauseEnabled, strongOnly) {
                if (settings.isPinSet &&
                    !isAuthenticated &&
                    canUseBiometric &&
                    !settings.mindfulPauseEnabled &&
                    !hasAutoPromptedBiometric
                ) {
                    if (store.getRemainingCooldownMs() <= 0L) {
                        hasAutoPromptedBiometric = true
                        promptMainBiometric(
                            subtitle = if (strongOnly) {
                                "Verify with fingerprint to open OneLock"
                            } else {
                                getString(R.string.biometric_settings_subtitle)
                            },
                            strongOnly = strongOnly,
                            onSuccess = {
                                store.resetFailedAttempts()
                                LockStateManager.authenticateMainSession()
                            }
                        )
                    }
                }
            }

            AjLockTheme(themeMode = settings.themeMode) {
                if (showExportPassphraseDialog) {
                    ExportBackupPassphraseDialog(
                        onConfirm = { passphrase ->
                            showExportPassphraseDialog = false
                            pendingExportPassphrase = passphrase
                            val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                            LockStateManager.isAwaitingExternalSystemFlow = true
                            exportBackupLauncher.launch("onelock-backup-$stamp.onelock")
                        },
                        onDismiss = { showExportPassphraseDialog = false }
                    )
                }

                pendingImportBytes?.let { bytes ->
                    ImportBackupPassphraseDialog(
                        errorMessage = importErrorMessage,
                        onDecrypt = { passphrase ->
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    BackupManager.importEncrypted(bytes, passphrase, packageName)
                                }
                                when (res) {
                                    is BackupDecryptResult.Success -> {
                                        pendingImportBytes = null
                                        importErrorMessage = null
                                        pendingRestoreData = res.data
                                    }
                                    is BackupDecryptResult.Error -> {
                                        importErrorMessage = res.message
                                    }
                                }
                            }
                        },
                        onDismiss = {
                            pendingImportBytes = null
                            importErrorMessage = null
                        }
                    )
                }

                pendingRestoreData?.let { data ->
                    ConfirmRestoreBackupDialog(
                        data = data,
                        onConfirmRestore = {
                            store.applyRestoredBackup(data)
                            pendingRestoreData = null
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    "Restored ${data.lockedPackages.size} apps, ${data.schedules.size} schedules, ${data.profiles.size} profiles."
                                )
                            }
                        },
                        onDismiss = { pendingRestoreData = null }
                    )
                }

                when {
                    !settings.isPinSet -> {
                        PinSetupScreen(
                            isChangingExistingPin = false,
                            onPinConfirmed = { newPin ->
                                store.saveNewPin(newPin)
                                LockStateManager.authenticateMainSession()
                            }
                        )
                    }

                    !isAuthenticated -> {
                        LockGateContent(
                            appName = getString(R.string.app_name),
                            appIcon = null,
                            subtitle = if (canUseBiometric) {
                                "Authenticate to view apps & settings"
                            } else {
                                "Enter your PIN to view apps & settings"
                            },
                            showFingerprint = canUseBiometric,
                            store = store,
                            lockScreenStyle = settings.lockScreenStyle,
                            customMessage = settings.lockScreenMessage,
                            scrambledKeypad = settings.scrambledKeypadEnabled,
                            scrambleSeed = currentScrambleSeed,
                            keypadAlignment = settings.keypadAlignment,
                            mindfulPauseEnabled = settings.mindfulPauseEnabled,
                            keypadHapticsEnabled = settings.keypadHapticsEnabled,
                            showDateAndBattery = settings.showLockBatteryDateEnabled,
                            bigClockEnabled = settings.bigClockEnabled,
                            strongBiometricOnly = strongOnly,
                            onMindfulPauseFinished = {
                                if (canUseBiometric &&
                                    !hasAutoPromptedBiometric &&
                                    store.getRemainingCooldownMs() <= 0L
                                ) {
                                    hasAutoPromptedBiometric = true
                                    promptMainBiometric(
                                        subtitle = if (strongOnly) {
                                            "Verify with fingerprint to open OneLock"
                                        } else {
                                            getString(R.string.biometric_settings_subtitle)
                                        },
                                        strongOnly = strongOnly,
                                        onSuccess = {
                                            store.resetFailedAttempts()
                                            LockStateManager.authenticateMainSession()
                                        }
                                    )
                                }
                            },
                            onUnlocked = {
                                LockStateManager.authenticateMainSession()
                            },
                            onRequestFingerprint = {
                                promptMainBiometric(
                                    subtitle = if (strongOnly) {
                                        "Verify with fingerprint to open OneLock"
                                    } else {
                                        getString(R.string.biometric_settings_subtitle)
                                    },
                                    strongOnly = strongOnly,
                                    onSuccess = {
                                        store.resetFailedAttempts()
                                        LockStateManager.authenticateMainSession()
                                    }
                                )
                            }
                        )
                    }

                    flowState == MainFlowState.REAUTH_FOR_CHANGE_PIN -> {
                        BackHandler { flowState = MainFlowState.NORMAL }
                        LockGateContent(
                            appName = "Change PIN",
                            appIcon = null,
                            subtitle = if (strongOnly) {
                                "Confirm your PIN or fingerprint first"
                            } else {
                                "Confirm your PIN, fingerprint, or face first"
                            },
                            showFingerprint = canUseBiometric,
                            store = store,
                            lockScreenStyle = settings.lockScreenStyle,
                            scrambledKeypad = settings.scrambledKeypadEnabled,
                            scrambleSeed = currentScrambleSeed + 17,
                            keypadAlignment = settings.keypadAlignment,
                            keypadHapticsEnabled = settings.keypadHapticsEnabled,
                            showDateAndBattery = settings.showLockBatteryDateEnabled,
                            bigClockEnabled = settings.bigClockEnabled,
                            strongBiometricOnly = strongOnly,
                            onUnlocked = { flowState = MainFlowState.CHANGE_PIN },
                            onRequestFingerprint = {
                                promptMainBiometric(
                                    subtitle = getString(R.string.biometric_change_pin_subtitle),
                                    strongOnly = strongOnly,
                                    onSuccess = {
                                        store.resetFailedAttempts()
                                        flowState = MainFlowState.CHANGE_PIN
                                    }
                                )
                            },
                            onCancel = { flowState = MainFlowState.NORMAL }
                        )
                    }

                    flowState == MainFlowState.CHANGE_PIN -> {
                        BackHandler { flowState = MainFlowState.NORMAL }
                        PinSetupScreen(
                            isChangingExistingPin = true,
                            onPinConfirmed = { newPin ->
                                store.saveNewPin(newPin)
                                flowState = MainFlowState.NORMAL
                                scope.launch {
                                    snackbarHostState.showSnackbar("PIN updated securely.")
                                }
                            },
                            onCancel = { flowState = MainFlowState.NORMAL }
                        )
                    }

                    flowState == MainFlowState.PREVIEW_LOCK_SCREEN -> {
                        BackHandler { flowState = MainFlowState.NORMAL }
                        LockGateContent(
                            appName = getString(R.string.app_name),
                            appIcon = null,
                            subtitle = "Enter any 4+ digits to close preview",
                            showFingerprint = canUseBiometric,
                            store = store,
                            lockScreenStyle = settings.lockScreenStyle,
                            customMessage = settings.lockScreenMessage,
                            scrambledKeypad = settings.scrambledKeypadEnabled,
                            scrambleSeed = currentScrambleSeed + 41,
                            keypadAlignment = settings.keypadAlignment,
                            mindfulPauseEnabled = settings.mindfulPauseEnabled,
                            keypadHapticsEnabled = settings.keypadHapticsEnabled,
                            showDateAndBattery = settings.showLockBatteryDateEnabled,
                            bigClockEnabled = settings.bigClockEnabled,
                            strongBiometricOnly = strongOnly,
                            isPreviewMode = true,
                            onUnlocked = { flowState = MainFlowState.NORMAL },
                            onRequestFingerprint = { flowState = MainFlowState.NORMAL },
                            onCancel = { flowState = MainFlowState.NORMAL },
                            cancelLabel = "Close preview"
                        )
                    }

                    else -> {
                        if (currentTab != MainTab.APPS) {
                            BackHandler { currentTab = MainTab.APPS }
                        }

                        MainDashboardShell(
                            currentTab = currentTab,
                            onSelectTab = { currentTab = it },
                            snackbarHostState = snackbarHostState
                        ) { modifier ->
                            when (currentTab) {
                                MainTab.APPS -> AppsScreen(
                                    apps = installedApps,
                                    isLoadingApps = isLoadingApps,
                                    lockedPackages = settings.lockedPackages,
                                    globalRelockTiming = settings.relockTiming,
                                    perAppRelockTimings = settings.perAppRelockTimings,
                                    schedules = settings.schedules,
                                    tempUnlockedExpiryWallMs = tempUnlockedExpiryWallMs,
                                    profiles = profiles,
                                    accessibilityEnabled = accessibilityEnabled,
                                    batteryUnrestricted = batteryUnrestricted,
                                    lockedFirstSortEnabled = settings.lockedFirstSortEnabled,
                                    onToggleLockedFirstSort = { store.setLockedFirstSortEnabled(it) },
                                    onToggleAppLock = { app, locked ->
                                        store.setAppLocked(app.packageName, locked)
                                        if (!locked) {
                                            LockStateManager.relockPackage(app.packageName, store)
                                        }
                                        if (locked && app.isSettingsApp) {
                                            scope.launch {
                                                snackbarHostState.showSnackbar(
                                                    "Settings locked — helps prevent casual uninstalls."
                                                )
                                            }
                                        }
                                    },
                                    onSetPerAppRelockTiming = { app, timing ->
                                        store.setPerAppRelockTiming(app.packageName, timing)
                                        scope.launch {
                                            val label = timing?.label ?: "default (${settings.relockTiming.label})"
                                            snackbarHostState.showSnackbar("${app.label} re-lock set to $label.")
                                        }
                                    },
                                    onTempUnlockApp = { app ->
                                        LockStateManager.markTemporarilyUnlockedForFiveMinutes(app.packageName, store)
                                        scope.launch {
                                            snackbarHostState.showSnackbar("${app.label} unlocked for 5 minutes.")
                                        }
                                    },
                                    onRelockAppNow = { app ->
                                        LockStateManager.relockPackage(app.packageName, store)
                                        scope.launch {
                                            snackbarHostState.showSnackbar("${app.label} re-locked.")
                                        }
                                    },
                                    onActivateUninstallGuard = {
                                        val matching = installedApps
                                            .filter { it.isSettingsApp || UNINSTALL_GUARD_PACKAGES.contains(it.packageName) }
                                            .map { it.packageName }
                                            .toSet()
                                        val added = store.addLockedPackages(matching)
                                        scope.launch {
                                            val msg = when {
                                                matching.isEmpty() -> "No system store/settings apps found to lock."
                                                added > 0 -> "Uninstall guard locked $added more sensitive ${if (added == 1) "app" else "apps"}."
                                                else -> "Uninstall guard apps are already locked."
                                            }
                                            snackbarHostState.showSnackbar(msg)
                                        }
                                    },
                                    onActivateSamsungGuard = {
                                        val matching = installedApps
                                            .filter { it.isSettingsApp || SAMSUNG_PRIVACY_GUARD_PACKAGES.contains(it.packageName) }
                                            .map { it.packageName }
                                            .toSet()
                                        val added = store.addLockedPackages(matching)
                                        scope.launch {
                                            val msg = when {
                                                matching.isEmpty() -> "No Samsung/privacy apps found to lock."
                                                added > 0 -> "Samsung privacy locked $added more ${if (added == 1) "app" else "apps"} (Gallery, My Files, Notes, Wallet, Settings)."
                                                else -> "Samsung privacy apps are already locked."
                                            }
                                            snackbarHostState.showSnackbar(msg)
                                        }
                                    },
                                    onLockExceptEssentials = {
                                        val toLock = installedApps
                                            .filterNot { ESSENTIAL_APP_PACKAGES.contains(it.packageName) }
                                            .map { it.packageName }
                                            .toSet()
                                        store.replaceLockedPackages(toLock)
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                "Locked ${toLock.size} apps (Phone, Messages, Camera, Maps & Clock stay open)."
                                            )
                                        }
                                    },
                                    onUnlockAll = {
                                        store.replaceLockedPackages(emptySet())
                                        scope.launch {
                                            snackbarHostState.showSnackbar("All apps unlocked. Saved profiles stay ready.")
                                        }
                                    },
                                    onSaveProfile = { name ->
                                        val ok = store.saveProfile(name, settings.lockedPackages)
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                if (ok) "Saved profile \"$name\"." else "Could not save profile (max 6)."
                                            )
                                        }
                                    },
                                    onUpdateProfile = { profile, newName, newPkgs ->
                                        val ok = store.updateProfile(profile.id, newName, newPkgs)
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                if (ok) {
                                                    "Updated \"$newName\" (${newPkgs.size} apps)."
                                                } else {
                                                    "Couldn't update profile (name may already exist)."
                                                }
                                            )
                                        }
                                    },
                                    onApplyProfile = { profile ->
                                        store.replaceLockedPackages(profile.packages)
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                "Applied \"${profile.name}\" (${profile.packages.size} apps locked)."
                                            )
                                        }
                                    },
                                    onDeleteProfile = { profile ->
                                        store.deleteProfile(profile.id)
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Removed \"${profile.name}\".")
                                        }
                                    },
                                    onOpenAccessibility = {
                                        DeviceSettingsHelper.openAccessibilitySettings(this@MainActivity)
                                    },
                                    onOpenBattery = {
                                        DeviceSettingsHelper.openBatterySettings(this@MainActivity)
                                    },
                                    onOpenGuide = { currentTab = MainTab.GUIDE },
                                    modifier = modifier
                                )

                                MainTab.SETTINGS -> SettingsScreen(
                                    settings = settings,
                                    installedApps = installedApps,
                                    attemptLogs = attemptLogs,
                                    biometricStatus = biometricStatus,
                                    biometricCapabilities = biometricCapabilities,
                                    biometricTestMessage = biometricTestMessage,
                                    accessibilityEnabled = accessibilityEnabled,
                                    batteryUnrestricted = batteryUnrestricted,
                                    isPlayingPreview = isPlayingPreview,
                                    songFeedbackMessage = songFeedbackMessage,
                                    onToggleBiometric = {
                                        biometricTestMessage = null
                                        store.setBiometricEnabled(it)
                                    },
                                    onToggleStrongBiometricOnly = {
                                        biometricTestMessage = null
                                        store.setStrongBiometricOnlyEnabled(it)
                                    },
                                    onTestBiometrics = {
                                        BiometricHelper.showPrompt(
                                            activity = this@MainActivity,
                                            title = getString(R.string.biometric_settings_title),
                                            subtitle = if (strongOnly) {
                                                "Testing fingerprint only (strict mode)"
                                            } else {
                                                "Testing Face & Fingerprint prompt"
                                            },
                                            negativeButtonText = "Done",
                                            strongOnly = strongOnly,
                                            onSuccess = {
                                                val msg = if (strongOnly) {
                                                    "Fingerprint verified successfully."
                                                } else {
                                                    "Verified! This is the prompt your phone uses to unlock."
                                                }
                                                biometricTestMessage = msg
                                                scope.launch { snackbarHostState.showSnackbar(msg) }
                                            },
                                            onFallbackToPin = {
                                                biometricTestMessage = "Prompt closed without unlocking."
                                            },
                                            onError = { err ->
                                                val msg = "Couldn't verify: $err"
                                                biometricTestMessage = msg
                                                scope.launch { snackbarHostState.showSnackbar(msg) }
                                            }
                                        )
                                    },
                                    onOpenBiometricSettings = {
                                        DeviceSettingsHelper.openSecuritySettings(this@MainActivity)
                                    },
                                    onRequestChangePin = { flowState = MainFlowState.REAUTH_FOR_CHANGE_PIN },
                                    onSelectRelockTiming = { timing ->
                                        store.setRelockTiming(timing)
                                    },
                                    onUpsertSchedule = { schedule ->
                                        val ok = store.upsertSchedule(schedule)
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                if (ok) "Saved schedule \"${schedule.name}\"." else "Max ${LockStore.MAX_SCHEDULES} schedules reached."
                                            )
                                        }
                                    },
                                    onToggleSchedule = { id, enabled ->
                                        store.toggleScheduleEnabled(id, enabled)
                                    },
                                    onDeleteSchedule = { id ->
                                        store.deleteSchedule(id)
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Schedule deleted.")
                                        }
                                    },
                                    onRequestExportBackup = {
                                        showExportPassphraseDialog = true
                                    },
                                    onRequestImportBackup = {
                                        LockStateManager.isAwaitingExternalSystemFlow = true
                                        importBackupLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                                    },
                                    onToggleScrambledKeypad = { store.setScrambledKeypadEnabled(it) },
                                    onToggleFlipToLock = { store.setFlipToLockEnabled(it) },
                                    onToggleShakeToLock = { store.setShakeToLockEnabled(it) },
                                    onToggleMindfulPause = { store.setMindfulPauseEnabled(it) },
                                    onToggleLockOnCharging = { store.setLockOnChargingEnabled(it) },
                                    onToggleLockOnPowerSave = { store.setLockOnPowerSaveEnabled(it) },
                                    onToggleFlagSecure = { store.setFlagSecureEnabled(it) },
                                    onClearAttemptLogs = {
                                        store.clearAttemptLogs()
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Wrong attempts log cleared.")
                                        }
                                    },
                                    onToggleUnlockSong = { enabled ->
                                        songFeedbackMessage = null
                                        store.setUnlockSongEnabled(enabled)
                                        if (enabled && settings.unlockSongUri == null) {
                                            LockStateManager.isAwaitingExternalSystemFlow = true
                                            audioPickerLauncher.launch(arrayOf("audio/*"))
                                        }
                                    },
                                    onPickAudioFile = {
                                        songFeedbackMessage = null
                                        LockStateManager.isAwaitingExternalSystemFlow = true
                                        audioPickerLauncher.launch(arrayOf("audio/*"))
                                    },
                                    onRemoveAudioFile = {
                                        UnlockSoundPlayer.stop(this@MainActivity)
                                        store.setUnlockSong(null, null)
                                        songFeedbackMessage = null
                                    },
                                    onSelectSongDuration = { store.setUnlockSongDurationSeconds(it) },
                                    onChangeSongVolume = { store.setUnlockSongVolumePercent(it) },
                                    onToggleRandomSongClip = { store.setRandomSongClipEnabled(it) },
                                    onTestPlayOrStopSong = {
                                        if (isPlayingPreview) {
                                            UnlockSoundPlayer.stop(this@MainActivity)
                                            songFeedbackMessage = null
                                        } else {
                                            val result = UnlockSoundPlayer.playIfAllowed(
                                                context = this@MainActivity,
                                                uriString = settings.unlockSongUri,
                                                durationSeconds = settings.unlockSongDurationSeconds,
                                                enabled = true,
                                                volumePercent = settings.unlockSongVolumePercent,
                                                randomStart = settings.randomSongClipEnabled,
                                                ignoreEnabledToggle = true
                                            )
                                            songFeedbackMessage = when (result) {
                                                UnlockSoundPlayer.PlayResult.STARTED -> null
                                                UnlockSoundPlayer.PlayResult.MUTED_BY_RINGER ->
                                                    "Phone is on silent or vibrate — unlock song stayed quiet."
                                                UnlockSoundPlayer.PlayResult.BLOCKED_BY_CALL ->
                                                    "A call or another priority sound is active — staying quiet."
                                                UnlockSoundPlayer.PlayResult.ERROR ->
                                                    "Could not play that audio file. Please pick another file."
                                                UnlockSoundPlayer.PlayResult.DISABLED_OR_EMPTY ->
                                                    "Choose an audio file first."
                                            }
                                        }
                                    },
                                    onOpenAccessibility = {
                                        DeviceSettingsHelper.openAccessibilitySettings(this@MainActivity)
                                    },
                                    onOpenBattery = {
                                        DeviceSettingsHelper.openBatterySettings(this@MainActivity)
                                    },
                                    onLockNow = {
                                        LockStateManager.lockAllNow(this@MainActivity)
                                    },
                                    onSelectTheme = { store.setThemeMode(it) },
                                    onSelectLockScreenStyle = { store.setLockScreenStyle(it) },
                                    onSelectKeypadAlignment = { store.setKeypadAlignment(it) },
                                    onSaveLockScreenMessage = { msg ->
                                        store.setLockScreenMessage(msg)
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Lock screen message saved.")
                                        }
                                    },
                                    onToggleKeypadHaptics = { store.setKeypadHapticsEnabled(it) },
                                    onToggleLockBatteryDate = { store.setShowLockBatteryDateEnabled(it) },
                                    onToggleBigClock = { store.setBigClockEnabled(it) },
                                    onToggleHideAppName = { store.setHideAppNameOnLockScreenEnabled(it) },
                                    onPreviewLockScreen = {
                                        scrambleSeed.intValue += 1
                                        flowState = MainFlowState.PREVIEW_LOCK_SCREEN
                                    },
                                    modifier = modifier
                                )

                                MainTab.GUIDE -> GuideScreen(
                                    settings = settings,
                                    accessibilityEnabled = accessibilityEnabled,
                                    batteryUnrestricted = batteryUnrestricted,
                                    biometricStatus = biometricStatus,
                                    onOpenAccessibility = {
                                        DeviceSettingsHelper.openAccessibilitySettings(this@MainActivity)
                                    },
                                    onOpenBattery = {
                                        DeviceSettingsHelper.openBatterySettings(this@MainActivity)
                                    },
                                    onOpenSecuritySettings = {
                                        DeviceSettingsHelper.openSecuritySettings(this@MainActivity)
                                    },
                                    modifier = modifier
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        LockStateManager.isAwaitingExternalSystemFlow = false
        resumeTick.intValue += 1
    }

    override fun onStop() {
        super.onStop()
        UnlockSoundPlayer.stop(this)
        if (!isChangingConfigurations &&
            !LockStateManager.isAwaitingExternalSystemFlow &&
            !LockStateManager.isBiometricPromptActive
        ) {
            LockStateManager.lockMainSession()
            hasAutoPromptedBiometric = false
        }
    }

    private fun applyFlagSecure(enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun promptMainBiometric(
        subtitle: String,
        strongOnly: Boolean,
        onSuccess: () -> Unit
    ) {
        BiometricHelper.showPrompt(
            activity = this,
            title = getString(R.string.biometric_settings_title),
            subtitle = subtitle,
            negativeButtonText = getString(R.string.biometric_negative),
            strongOnly = strongOnly,
            onSuccess = onSuccess
        )
    }
}

@Composable
private fun MainDashboardShell(
    currentTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    snackbarHostState: SnackbarHostState,
    content: @Composable (Modifier) -> Unit
) {
    val ajColors = LocalAjColors.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useRail = maxWidth >= 680.dp

        if (useRail) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavigationRail(
                        containerColor = ajColors.cardSurface
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { onSelectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        content(Modifier.widthIn(max = 720.dp))
                    }
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier.padding(bottom = 86.dp)
                        )
                    },
                    contentWindowInsets = WindowInsets.safeDrawing
                ) { innerPadding ->
                    content(Modifier.padding(innerPadding))
                }

                // Floating Samsung One UI 7–9 Pill Navigation Bar
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(34.dp),
                        color = ajColors.cardSurface.copy(alpha = if (ajColors.isDark) 0.94f else 0.96f),
                        shadowElevation = if (ajColors.isDark) 0.dp else 10.dp,
                        border = BorderStroke(
                            width = 0.8.dp,
                            color = ajColors.divider
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 380.dp)
                            .height(66.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MainTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                val interaction = remember { MutableInteractionSource() }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .clip(RoundedCornerShape(26.dp))
                                        .background(
                                            if (selected) {
                                                MaterialTheme.colorScheme.primaryContainer.copy(
                                                    alpha = if (ajColors.isDark) 0.85f else 0.9f
                                                )
                                            } else {
                                                androidx.compose.ui.graphics.Color.Transparent
                                            }
                                        )
                                        .clickable(
                                            interactionSource = interaction,
                                            indication = null,
                                            onClick = { onSelectTab(tab) }
                                        )
                                        .testTag(tab.testTag),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                            tint = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Text(
                                            text = tab.label,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
