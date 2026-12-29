package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.annotation.DrawableRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.AppSettings
import com.example.core.AttemptLogEntry
import com.example.core.BiometricCapabilities
import com.example.core.BiometricStatus
import com.example.core.InstalledApp
import com.example.core.KeypadAlignment
import com.example.core.LockSchedule
import com.example.core.LockScreenStyle
import com.example.core.LockStore
import com.example.core.RelockTiming
import com.example.core.ThemeMode
import com.example.ui.components.OneUiAssetBadge
import com.example.ui.components.OneUiDivider
import com.example.ui.components.OneUiGroupedCard
import com.example.ui.components.OneUiIconBadge
import com.example.ui.components.OneUiLargeHeader
import com.example.ui.components.OneUiSectionLabel
import com.example.ui.components.OneUiSwitch
import com.example.ui.theme.LocalAjColors
import com.example.ui.theme.SamsungCatAmber
import com.example.ui.theme.SamsungCatBlue
import com.example.ui.theme.SamsungCatCoral
import com.example.ui.theme.SamsungCatEmerald
import com.example.ui.theme.SamsungCatIndigo
import com.example.ui.theme.SamsungCatPink
import com.example.ui.theme.SamsungCatPurple
import com.example.ui.theme.SamsungCatSlate
import com.example.ui.theme.SamsungCatTeal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: AppSettings,
    installedApps: List<InstalledApp>,
    attemptLogs: List<AttemptLogEntry>,
    biometricStatus: BiometricStatus,
    biometricCapabilities: BiometricCapabilities,
    biometricTestMessage: String?,
    accessibilityEnabled: Boolean,
    batteryUnrestricted: Boolean,
    isPlayingPreview: Boolean,
    songFeedbackMessage: String?,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleStrongBiometricOnly: (Boolean) -> Unit,
    onTestBiometrics: () -> Unit,
    onOpenBiometricSettings: () -> Unit,
    onRequestChangePin: () -> Unit,
    onSelectRelockTiming: (RelockTiming) -> Unit,
    onUpsertSchedule: (LockSchedule) -> Unit,
    onToggleSchedule: (String, Boolean) -> Unit,
    onDeleteSchedule: (String) -> Unit,
    onRequestExportBackup: () -> Unit,
    onRequestImportBackup: () -> Unit,
    onToggleScrambledKeypad: (Boolean) -> Unit,
    onToggleFlipToLock: (Boolean) -> Unit,
    onToggleShakeToLock: (Boolean) -> Unit,
    onToggleMindfulPause: (Boolean) -> Unit,
    onToggleLockOnCharging: (Boolean) -> Unit,
    onToggleLockOnPowerSave: (Boolean) -> Unit,
    onToggleFlagSecure: (Boolean) -> Unit,
    onClearAttemptLogs: () -> Unit,
    onToggleUnlockSong: (Boolean) -> Unit,
    onPickAudioFile: () -> Unit,
    onRemoveAudioFile: () -> Unit,
    onSelectSongDuration: (Int) -> Unit,
    onChangeSongVolume: (Int) -> Unit,
    onToggleRandomSongClip: (Boolean) -> Unit,
    onTestPlayOrStopSong: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenBattery: () -> Unit,
    onLockNow: () -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectLockScreenStyle: (LockScreenStyle) -> Unit,
    onSelectKeypadAlignment: (KeypadAlignment) -> Unit,
    onSaveLockScreenMessage: (String) -> Unit,
    onToggleKeypadHaptics: (Boolean) -> Unit,
    onToggleLockBatteryDate: (Boolean) -> Unit,
    onToggleBigClock: (Boolean) -> Unit,
    onToggleHideAppName: (Boolean) -> Unit,
    onPreviewLockScreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ajColors = LocalAjColors.current
    var showLogDialog by remember { mutableStateOf(false) }
    var showScheduleEditor by remember { mutableStateOf(false) }
    var editingSchedule by remember { mutableStateOf<LockSchedule?>(null) }
    var draftMessage by remember(settings.lockScreenMessage) { mutableStateOf(settings.lockScreenMessage) }

    if (showScheduleEditor) {
        ScheduleEditorDialog(
            existing = editingSchedule,
            installedApps = installedApps,
            onSave = { schedule ->
                onUpsertSchedule(schedule)
                showScheduleEditor = false
                editingSchedule = null
            },
            onDelete = { id ->
                onDeleteSchedule(id)
                showScheduleEditor = false
                editingSchedule = null
            },
            onDismiss = {
                showScheduleEditor = false
                editingSchedule = null
            }
        )
    }

    if (showLogDialog) {
        val formatter = remember { SimpleDateFormat("MMM d · h:mm a", Locale.getDefault()) }
        AlertDialog(
            onDismissRequest = { showLogDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = ajColors.cardSurface,
            title = { Text("Wrong PIN attempts", fontWeight = FontWeight.SemiBold) },
            text = {
                if (attemptLogs.isEmpty()) {
                    Text(
                        text = "No wrong PIN attempts recorded.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(attemptLogs) { entry ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = ajColors.coralSoft.copy(alpha = 0.7f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.appLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = formatter.format(Date(entry.timestampMs)),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "#${entry.failedCount}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = ajColors.coral
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLogDialog = false }) {
                    Text("Close", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                if (attemptLogs.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            onClearAttemptLogs()
                            showLogDialog = false
                        },
                        modifier = Modifier.testTag("clear_attempt_logs_button")
                    ) {
                        Text("Clear", color = ajColors.coral)
                    }
                }
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 112.dp)
    ) {
        item(key = "header") {
            OneUiLargeHeader(
                title = "Settings",
                subtitle = "Biometrics, lock behavior, sound & style",
                centered = true
            )
        }

        // Security Group (with authentic colorful Samsung Settings squircle icons!)
        item(key = "security_label") { OneUiSectionLabel("Security and privacy") }
        item(key = "security_card") {
            OneUiGroupedCard {
                SettingsSwitchRow(
                    icon = Icons.Rounded.Fingerprint,
                    assetIconRes = R.drawable.ic_onelock_biometric,
                    badgeColor = SamsungCatBlue,
                    title = "Biometric unlock",
                    subtitle = biometricCapabilities.summaryText(settings.strongBiometricOnlyEnabled),
                    checked = settings.biometricEnabled && biometricStatus == BiometricStatus.AVAILABLE,
                    enabled = biometricStatus == BiometricStatus.AVAILABLE,
                    testTag = "setting_biometric_switch",
                    onCheckedChange = onToggleBiometric
                )
                OneUiDivider()
                SettingsSwitchRow(
                    icon = Icons.Rounded.Security,
                    assetIconRes = R.drawable.ic_onelock_biometric,
                    badgeColor = SamsungCatIndigo,
                    title = "Strict fingerprint only",
                    subtitle = "Require strong fingerprint (skips Face unlock)",
                    checked = settings.strongBiometricOnlyEnabled,
                    enabled = settings.biometricEnabled,
                    testTag = "setting_strong_biometric_switch",
                    onCheckedChange = onToggleStrongBiometricOnly
                )
                OneUiDivider()
                SettingsActionRow(
                    icon = Icons.Rounded.Face,
                    badgeColor = SamsungCatTeal,
                    title = "Test biometrics",
                    subtitle = biometricTestMessage ?: when (biometricStatus) {
                        BiometricStatus.AVAILABLE -> "Check whether your phone shows Face or Fingerprint"
                        BiometricStatus.NONE_ENROLLED -> "Tap to set up Fingerprint or Face in phone Settings"
                        BiometricStatus.UNAVAILABLE -> "Biometrics aren't available on this device"
                    },
                    testTag = "setting_test_biometrics",
                    onClick = {
                        when (biometricStatus) {
                            BiometricStatus.AVAILABLE -> onTestBiometrics()
                            BiometricStatus.NONE_ENROLLED -> onOpenBiometricSettings()
                            BiometricStatus.UNAVAILABLE -> onOpenBiometricSettings()
                        }
                    }
                )
                OneUiDivider()
                SettingsActionRow(
                    icon = Icons.Rounded.Password,
                    assetIconRes = R.drawable.ic_onelock_pin,
                    badgeColor = SamsungCatAmber,
                    title = "Change PIN",
                    subtitle = "Requires auth first · 4 to 12 digits",
                    testTag = "setting_change_pin",
                    onClick = onRequestChangePin
                )
                OneUiDivider()
                SettingsSwitchRow(
                    icon = Icons.Rounded.Shuffle,
                    assetIconRes = R.drawable.ic_onelock_anti_snoop,
                    badgeColor = SamsungCatPurple,
                    title = "Scramble keypad",
                    subtitle = "Shuffle 0–9 order each time",
                    checked = settings.scrambledKeypadEnabled,
                    testTag = "setting_scramble_switch",
                    onCheckedChange = onToggleScrambledKeypad
                )
                OneUiDivider()
                SettingsSwitchRow(
                    icon = Icons.Rounded.ScreenLockPortrait,
                    assetIconRes = R.drawable.ic_onelock_smart_triggers,
                    badgeColor = SamsungCatTeal,
                    title = "Flip face-down to lock",
                    subtitle = "Auto-lock when laid face-down",
                    checked = settings.flipToLockEnabled,
                    testTag = "setting_flip_lock_switch",
                    onCheckedChange = onToggleFlipToLock
                )
                OneUiDivider()
                SettingsSwitchRow(
                    icon = Icons.Rounded.Vibration,
                    assetIconRes = R.drawable.ic_onelock_smart_triggers,
                    badgeColor = SamsungCatIndigo,
                    title = "Shake to lock",
                    subtitle = "Double-shake phone to lock all apps fast",
                    checked = settings.shakeToLockEnabled,
                    testTag = "setting_shake_lock_switch",
                    onCheckedChange = onToggleShakeToLock
                )
                OneUiDivider()
                SettingsSwitchRow(
                    icon = Icons.Rounded.SelfImprovement,
                    assetIconRes = R.drawable.ic_onelock_anti_snoop,
                    badgeColor = SamsungCatEmerald,
                    title = "Mindful 5s pause",
                    subtitle = "Calm breathing ring before unlocking (with Skip)",
                    checked = settings.mindfulPauseEnabled,
                    testTag = "setting_mindful_pause_switch",
                    onCheckedChange = onToggleMindfulPause
                )
                OneUiDivider()
                SettingsSwitchRow(
                    icon = Icons.Rounded.Power,
                    assetIconRes = R.drawable.ic_onelock_smart_triggers,
                    badgeColor = SamsungCatAmber,
                    title = "Lock when charging",
                    subtitle = "Relock all apps when a charger plugs in",
                    checked = settings.lockOnChargingEnabled,
                    testTag = "setting_lock_charging_switch",
                    onCheckedChange = onToggleLockOnCharging
                )
                OneUiDivider()
                SettingsSwitchRow(
                    icon = Icons.Rounded.BatterySaver,
                    assetIconRes = R.drawable.ic_onelock_smart_triggers,
                    badgeColor = SamsungCatEmerald,
                    title = "Lock on Power Saving",
                    subtitle = "Relock all apps when Galaxy Power Saving turns on",
                    checked = settings.lockOnPowerSaveEnabled,
                    testTag = "setting_lock_power_save_switch",
                    onCheckedChange = onToggleLockOnPowerSave
                )
                OneUiDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 10.dp)
                    ) {
                        OneUiAssetBadge(
                            iconRes = R.drawable.ic_onelock_smart_triggers,
                            contentDescription = null,
                            size = 40.dp
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Re-lock timing",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = settings.relockTiming.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RelockTiming.entries.forEach { timing ->
                            val selected = settings.relockTiming == timing
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    ajColors.cardSubtle
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable { onSelectRelockTiming(timing) }
                                    .testTag("setting_relock_timing_${timing.name.lowercase()}")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = timing.label,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
                OneUiDivider()
                SettingsSwitchRow(
                    icon = Icons.Rounded.Screenshot,
                    assetIconRes = R.drawable.ic_onelock_anti_snoop,
                    badgeColor = SamsungCatSlate,
                    title = "Block screenshots",
                    subtitle = "Enable on your phone (off for emulator preview)",
                    checked = settings.flagSecureEnabled,
                    testTag = "setting_flag_secure_switch",
                    onCheckedChange = onToggleFlagSecure
                )
                OneUiDivider()
                SettingsActionRow(
                    icon = Icons.Rounded.History,
                    assetIconRes = R.drawable.ic_onelock_wrong_pin,
                    badgeColor = if (attemptLogs.isEmpty()) SamsungCatIndigo else SamsungCatCoral,
                    title = "Wrong attempts log",
                    subtitle = if (attemptLogs.isEmpty()) {
                        "No entries · Auto-clears after 7 days"
                    } else {
                        "${attemptLogs.size} ${if (attemptLogs.size == 1) "entry" else "entries"} · Auto-clears after 7 days"
                    },
                    testTag = "setting_attempt_log_row",
                    onClick = { showLogDialog = true }
                )
                OneUiDivider()
                SettingsInfoRow(
                    icon = Icons.Rounded.LockClock,
                    assetIconRes = R.drawable.ic_onelock_pin,
                    badgeColor = SamsungCatBlue,
                    title = "Always relock on screen off",
                    subtitle = "On · Cooldown after 5 wrong tries"
                )
            }
        }

        // Time Schedules Group
        item(key = "schedules_label") { OneUiSectionLabel("Time schedules") }
        item(key = "schedules_card") {
            SchedulesCard(
                schedules = settings.schedules,
                onToggleSchedule = onToggleSchedule,
                onEditSchedule = { schedule ->
                    editingSchedule = schedule
                    showScheduleEditor = true
                },
                onAddSchedule = {
                    editingSchedule = null
                    showScheduleEditor = true
                }
            )
        }

        // Sounds Group
        item(key = "song_label") { OneUiSectionLabel("Sounds and unlock song") }
        item(key = "song_card") {
            OneUiGroupedCard {
                SettingsSwitchRow(
                    icon = Icons.Rounded.MusicNote,
                    assetIconRes = R.drawable.ic_onelock_unlock_song,
                    badgeColor = SamsungCatPink,
                    title = "Play song after unlock",
                    subtitle = "Quiet on silent/vibrate · Stops on call or exit",
                    checked = settings.unlockSongEnabled,
                    testTag = "setting_song_switch",
                    onCheckedChange = onToggleUnlockSong
                )
                OneUiDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onPickAudioFile)
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                        .testTag("setting_pick_audio_button"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OneUiIconBadge(
                        icon = Icons.Rounded.LibraryMusic,
                        containerColor = SamsungCatPurple,
                        iconTint = Color.White
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = settings.unlockSongTitle ?: "Choose audio file",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (settings.unlockSongUri != null) {
                                "Tap to change song"
                            } else {
                                "MP3, M4A, OGG, WAV"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (settings.unlockSongUri != null) {
                        IconButton(
                            onClick = onRemoveAudioFile,
                            modifier = Modifier.testTag("setting_remove_audio_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove selected song",
                                tint = ajColors.coral
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OneUiDivider()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp)
                ) {
                    Text(
                        text = "Play duration",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = ajColors.cardSubtle,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(5, 10, 30).forEach { seconds ->
                                val selected = settings.unlockSongDurationSeconds == seconds
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) ajColors.cardSurface else Color.Transparent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clickable { onSelectSongDuration(seconds) }
                                        .testTag("song_duration_${seconds}s")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "$seconds sec",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Volume cap",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "${settings.unlockSongVolumePercent}%",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = settings.unlockSongVolumePercent.toFloat(),
                        onValueChange = { onChangeSongVolume(it.roundToInt()) },
                        valueRange = 10f..100f,
                        modifier = Modifier.testTag("song_volume_slider")
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleRandomSongClip(!settings.randomSongClipEnabled) }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Random song clip",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Start at a fresh random moment each unlock",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OneUiSwitch(
                            checked = settings.randomSongClipEnabled,
                            onCheckedChange = onToggleRandomSongClip,
                            modifier = Modifier.testTag("setting_random_clip_switch")
                        )
                    }

                    if (settings.unlockSongUri != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onTestPlayOrStopSong,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("song_test_play_button")
                        ) {
                            Icon(
                                imageVector = if (isPlayingPreview) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isPlayingPreview) "Stop preview" else "Test play (${settings.unlockSongDurationSeconds}s)"
                            )
                        }
                    }

                    if (!songFeedbackMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = songFeedbackMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SamsungCatAmber
                        )
                    }
                }
            }
        }

        // Device Care & Battery
        item(key = "system_label") { OneUiSectionLabel("Device care and permissions") }
        item(key = "system_card") {
            OneUiGroupedCard {
                SettingsActionRow(
                    icon = Icons.Rounded.Shield,
                    assetIconRes = R.drawable.ic_onelock_app_locking,
                    badgeColor = if (accessibilityEnabled) SamsungCatEmerald else SamsungCatCoral,
                    title = "Accessibility Service",
                    subtitle = if (accessibilityEnabled) "On · OneLock Protection" else "Off · Tap to enable",
                    testTag = "setting_accessibility_row",
                    onClick = onOpenAccessibility
                )
                OneUiDivider()
                SettingsActionRow(
                    icon = Icons.Rounded.BatteryChargingFull,
                    assetIconRes = R.drawable.ic_onelock_setup_guide,
                    badgeColor = if (batteryUnrestricted) SamsungCatEmerald else SamsungCatAmber,
                    title = "Battery",
                    subtitle = if (batteryUnrestricted) "Unrestricted" else "Tap → Battery → Unrestricted (Samsung)",
                    testTag = "setting_battery_row",
                    onClick = onOpenBattery
                )
                OneUiDivider()
                SettingsInfoRow(
                    icon = Icons.Rounded.Shield,
                    assetIconRes = R.drawable.ic_onelock_anti_snoop,
                    badgeColor = SamsungCatSlate,
                    title = "Usage Access & Overlay",
                    subtitle = "Not needed — OneLock uses Accessibility Service only"
                )
                OneUiDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Button(
                        onClick = onLockNow,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("setting_lock_now_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Lock all apps now", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Encrypted Offline Backup & Transfer
        item(key = "backup_label") { OneUiSectionLabel("Backup and transfer") }
        item(key = "backup_card") {
            OneUiGroupedCard {
                SettingsActionRow(
                    icon = Icons.Rounded.SaveAlt,
                    badgeColor = SamsungCatBlue,
                    title = "Export encrypted backup",
                    subtitle = "Save apps, schedules & settings offline (no PIN)",
                    testTag = "setting_export_backup_row",
                    onClick = onRequestExportBackup
                )
                OneUiDivider()
                SettingsActionRow(
                    icon = Icons.Rounded.Restore,
                    badgeColor = SamsungCatEmerald,
                    title = "Import encrypted backup",
                    subtitle = "Restore from a .onelock file (keeps current PIN)",
                    testTag = "setting_import_backup_row",
                    onClick = onRequestImportBackup
                )
            }
        }

        // Display & Wallpaper
        item(key = "appearance_label") { OneUiSectionLabel("Display and lock screen") }
        item(key = "appearance_card") {
            OneUiGroupedCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 12.dp)
                    ) {
                        OneUiAssetBadge(
                            iconRes = R.drawable.ic_onelock_themes,
                            contentDescription = null,
                            size = 40.dp
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = "Theme",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Match Galaxy One UI system mode",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = ajColors.cardSubtle,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                val selected = settings.themeMode == mode
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) ajColors.cardSurface else Color.Transparent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clickable { onSelectTheme(mode) }
                                        .testTag("theme_mode_${mode.name.lowercase()}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                OneUiDivider()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 12.dp)
                    ) {
                        OneUiAssetBadge(
                            iconRes = R.drawable.ic_onelock_themes,
                            contentDescription = null,
                            size = 40.dp
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = "Lock screen mood",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "One UI, AMOLED, Ocean, Emerald, or Sunset",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LockScreenStyle.entries.forEach { style ->
                            val selected = settings.lockScreenStyle == style
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    ajColors.cardSubtle
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable { onSelectLockScreenStyle(style) }
                                    .testTag("lock_style_${style.name.lowercase()}")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 18.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = style.label,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 10.dp)
                    ) {
                        OneUiIconBadge(
                            icon = Icons.Rounded.Swipe,
                            containerColor = SamsungCatTeal,
                            iconTint = Color.White
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = "One-handed keypad",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Shift digits toward your thumb on Galaxy A34",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = ajColors.cardSubtle,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            KeypadAlignment.entries.forEach { alignment ->
                                val selected = settings.keypadAlignment == alignment
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) ajColors.cardSurface else Color.Transparent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clickable { onSelectKeypadAlignment(alignment) }
                                        .testTag("keypad_align_${alignment.name.lowercase()}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = alignment.label,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = draftMessage,
                        onValueChange = {
                            if (it.length <= LockStore.MAX_LOCK_MESSAGE_LENGTH) draftMessage = it
                        },
                        label = { Text("Custom lock message") },
                        placeholder = { Text("e.g. Private space") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lock_message_input")
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = { onSaveLockScreenMessage(draftMessage) },
                            modifier = Modifier.testTag("lock_message_save_button")
                        ) {
                            Text("Save message", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = onPreviewLockScreen,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("preview_lock_screen_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Preview lock screen")
                    }
                }

                OneUiDivider()

                SettingsSwitchRow(
                    icon = Icons.Rounded.VisibilityOff,
                    badgeColor = SamsungCatSlate,
                    title = "Hide locked app name",
                    subtitle = "Show \"Protected app\" instead of app name & icon",
                    checked = settings.hideAppNameOnLockScreenEnabled,
                    testTag = "setting_hide_app_name_switch",
                    onCheckedChange = onToggleHideAppName
                )
                OneUiDivider()
                SettingsSwitchRow(
                    icon = Icons.Rounded.Vibration,
                    badgeColor = SamsungCatIndigo,
                    title = "Keypad vibration",
                    subtitle = "Gentle tap feedback on number keys",
                    checked = settings.keypadHapticsEnabled,
                    testTag = "setting_haptics_switch",
                    onCheckedChange = onToggleKeypadHaptics
                )
                OneUiDivider()
                SettingsSwitchRow(
                    icon = Icons.Rounded.CalendarToday,
                    badgeColor = SamsungCatEmerald,
                    title = "Date and battery %",
                    subtitle = "Show Galaxy-style date and charge level",
                    checked = settings.showLockBatteryDateEnabled,
                    testTag = "setting_lock_date_battery_switch",
                    onCheckedChange = onToggleLockBatteryDate
                )
                OneUiDivider()
                SettingsSwitchRow(
                    icon = Icons.Rounded.Schedule,
                    badgeColor = SamsungCatBlue,
                    title = "One UI big clock",
                    subtitle = "Show oversized Galaxy lock screen clock",
                    checked = settings.bigClockEnabled,
                    testTag = "setting_big_clock_switch",
                    onCheckedChange = onToggleBigClock
                )
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    badgeColor: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    enabled: Boolean = true,
    @DrawableRes assetIconRes: Int? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (assetIconRes != null) {
            OneUiAssetBadge(iconRes = assetIconRes, contentDescription = null, size = 40.dp)
        } else {
            OneUiIconBadge(icon = icon, containerColor = badgeColor, iconTint = Color.White)
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        OneUiSwitch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    badgeColor: Color,
    title: String,
    subtitle: String,
    testTag: String,
    @DrawableRes assetIconRes: Int? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (assetIconRes != null) {
            OneUiAssetBadge(iconRes = assetIconRes, contentDescription = null, size = 40.dp)
        } else {
            OneUiIconBadge(icon = icon, containerColor = badgeColor, iconTint = Color.White)
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsInfoRow(
    icon: ImageVector,
    badgeColor: Color,
    title: String,
    subtitle: String,
    @DrawableRes assetIconRes: Int? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (assetIconRes != null) {
            OneUiAssetBadge(iconRes = assetIconRes, contentDescription = null, size = 40.dp)
        } else {
            OneUiIconBadge(icon = icon, containerColor = badgeColor, iconTint = Color.White)
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
