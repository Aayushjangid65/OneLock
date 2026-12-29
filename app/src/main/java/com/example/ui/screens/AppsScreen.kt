package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.AppProfile
import com.example.core.EffectiveLockReason
import com.example.core.EffectiveLockStatus
import com.example.core.InstalledApp
import com.example.core.InstalledAppsRepository
import com.example.core.LockRuleEvaluator
import com.example.core.LockSchedule
import com.example.core.RelockTiming
import com.example.core.ScheduleMode
import com.example.ui.components.OneUiAssetBadge
import com.example.ui.components.OneUiDivider
import com.example.ui.components.OneUiGroupedCard
import com.example.ui.components.OneUiIconBadge
import com.example.ui.components.OneUiLargeHeader
import com.example.ui.components.OneUiProtectionRingCard
import com.example.ui.components.OneUiSectionLabel
import com.example.ui.components.OneUiSwitch
import com.example.ui.theme.LocalAjColors
import com.example.ui.theme.SamsungCatAmber
import com.example.ui.theme.SamsungCatCoral
import com.example.ui.theme.SamsungCatEmerald

enum class AppFilter(val label: String) {
    ALL("All"),
    LOCKED("Locked"),
    UNLOCKED("Unlocked")
}

@Composable
fun AppsScreen(
    apps: List<InstalledApp>,
    isLoadingApps: Boolean,
    lockedPackages: Set<String>,
    globalRelockTiming: RelockTiming,
    perAppRelockTimings: Map<String, RelockTiming>,
    schedules: List<LockSchedule>,
    tempUnlockedExpiryWallMs: Map<String, Long>,
    profiles: List<AppProfile>,
    accessibilityEnabled: Boolean,
    batteryUnrestricted: Boolean,
    lockedFirstSortEnabled: Boolean,
    onToggleLockedFirstSort: (Boolean) -> Unit,
    onToggleAppLock: (InstalledApp, Boolean) -> Unit,
    onSetPerAppRelockTiming: (InstalledApp, RelockTiming?) -> Unit,
    onTempUnlockApp: (InstalledApp) -> Unit,
    onRelockAppNow: (InstalledApp) -> Unit,
    onActivateUninstallGuard: () -> Unit,
    onActivateSamsungGuard: () -> Unit,
    onLockExceptEssentials: () -> Unit,
    onUnlockAll: () -> Unit,
    onSaveProfile: (String) -> Unit,
    onUpdateProfile: (AppProfile, String, Set<String>) -> Unit,
    onApplyProfile: (AppProfile) -> Unit,
    onDeleteProfile: (AppProfile) -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenGuide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ajColors = LocalAjColors.current
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(AppFilter.ALL) }
    var showSaveProfileDialog by remember { mutableStateOf(false) }
    var showUnlockAllDialog by remember { mutableStateOf(false) }
    var newProfileName by remember { mutableStateOf("") }
    var profileToManage by remember { mutableStateOf<AppProfile?>(null) }
    var selectedAppForRules by remember { mutableStateOf<InstalledApp?>(null) }

    val filteredApps = remember(apps, lockedPackages, searchQuery, activeFilter, lockedFirstSortEnabled) {
        val q = searchQuery.trim().lowercase()
        val matched = apps.filter { app ->
            val isLocked = lockedPackages.contains(app.packageName)
            val matchesFilter = when (activeFilter) {
                AppFilter.ALL -> true
                AppFilter.LOCKED -> isLocked
                AppFilter.UNLOCKED -> !isLocked
            }
            val matchesQuery = q.isEmpty() ||
                app.label.lowercase().contains(q) ||
                app.packageName.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
        if (lockedFirstSortEnabled && activeFilter == AppFilter.ALL) {
            matched.sortedWith(
                compareByDescending<InstalledApp> { lockedPackages.contains(it.packageName) }
                    .thenBy { it.label.lowercase() }
            )
        } else {
            matched
        }
    }

    val score = when {
        accessibilityEnabled && batteryUnrestricted -> 100
        accessibilityEnabled -> 75
        batteryUnrestricted -> 50
        else -> 35
    }
    val ringColor = when {
        !accessibilityEnabled -> ajColors.coral
        !batteryUnrestricted -> ajColors.amber
        else -> ajColors.emerald
    }

    if (showSaveProfileDialog) {
        AlertDialog(
            onDismissRequest = {
                showSaveProfileDialog = false
                newProfileName = ""
            },
            shape = RoundedCornerShape(28.dp),
            containerColor = ajColors.cardSurface,
            title = { Text("Save lock profile", fontWeight = FontWeight.SemiBold) },
            text = {
                Column {
                    Text(
                        text = "Save your current ${lockedPackages.size} locked ${if (lockedPackages.size == 1) "app" else "apps"} as a one-tap profile.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = newProfileName,
                        onValueChange = { if (it.length <= 24) newProfileName = it },
                        placeholder = { Text("e.g. Work, Sleep, Travel") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_name_input")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newProfileName.trim().isNotEmpty(),
                    onClick = {
                        onSaveProfile(newProfileName.trim())
                        showSaveProfileDialog = false
                        newProfileName = ""
                    },
                    modifier = Modifier.testTag("profile_save_confirm")
                ) {
                    Text("Save", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showSaveProfileDialog = false
                        newProfileName = ""
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    profileToManage?.let { profile ->
        var editName by remember(profile.id) { mutableStateOf(profile.name) }
        val sameAsCurrent = profile.packages == lockedPackages
        AlertDialog(
            onDismissRequest = { profileToManage = null },
            shape = RoundedCornerShape(28.dp),
            containerColor = ajColors.cardSurface,
            title = { Text("Edit profile", fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { if (it.length <= 24) editName = it },
                        label = { Text("Profile name") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_edit_name_input")
                    )
                    Text(
                        text = "Currently stores ${profile.packages.size} ${if (profile.packages.size == 1) "app" else "apps"}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ajColors.cardSubtle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = editName.trim().isNotEmpty()) {
                                onUpdateProfile(profile, editName.trim(), lockedPackages)
                                profileToManage = null
                            }
                            .testTag("profile_update_current_button")
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(
                                text = if (sameAsCurrent) "Save name change" else "Update with current ${lockedPackages.size} locked apps",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (sameAsCurrent) {
                                    "Keeps the same locked apps list"
                                } else {
                                    "Replaces profile apps with your current selection"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onApplyProfile(profile)
                        profileToManage = null
                    },
                    modifier = Modifier.testTag("profile_apply_button")
                ) {
                    Text("Apply", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onDeleteProfile(profile)
                        profileToManage = null
                    },
                    modifier = Modifier.testTag("profile_delete_button")
                ) {
                    Text("Delete", color = ajColors.coral)
                }
            }
        )
    }

    if (showUnlockAllDialog) {
        AlertDialog(
            onDismissRequest = { showUnlockAllDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = ajColors.cardSurface,
            title = { Text("Unlock all apps?", fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    text = "This removes the lock from all ${lockedPackages.size} ${if (lockedPackages.size == 1) "app" else "apps"}. Your saved profiles and PIN stay intact.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUnlockAll()
                        showUnlockAllDialog = false
                    },
                    modifier = Modifier.testTag("unlock_all_confirm")
                ) {
                    Text("Unlock all", color = ajColors.coral, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnlockAllDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    selectedAppForRules?.let { app ->
        val isManuallyLocked = lockedPackages.contains(app.packageName)
        val effectiveStatus = LockRuleEvaluator.evaluateNow(
            packageName = app.packageName,
            isManuallyLocked = isManuallyLocked,
            schedules = schedules
        )
        val tempExpiry = tempUnlockedExpiryWallMs[app.packageName]
        val remainingTempMin = if (tempExpiry == null) {
            0
        } else {
            val leftMs = tempExpiry - System.currentTimeMillis()
            if (leftMs <= 0L) 0 else kotlin.math.ceil(leftMs / 60_000.0).toInt()
        }
        val relatedSchedules = schedules.filter { s ->
            when (s.mode) {
                ScheduleMode.UNLOCK_DURING -> s.packages.isEmpty() || s.packages.contains(app.packageName)
                ScheduleMode.LOCK_DURING -> s.packages.contains(app.packageName)
            }
        }
        AppRulesBottomSheet(
            app = app,
            isManuallyLocked = isManuallyLocked,
            effectiveStatus = effectiveStatus,
            globalRelockTiming = globalRelockTiming,
            overrideRelockTiming = perAppRelockTimings[app.packageName],
            tempUnlockRemainingMinutes = remainingTempMin,
            relatedSchedules = relatedSchedules,
            onToggleLock = { onToggleAppLock(app, it) },
            onSelectRelockTiming = { timing -> onSetPerAppRelockTiming(app, timing) },
            onTempUnlockFiveMin = { onTempUnlockApp(app) },
            onRelockNow = { onRelockAppNow(app) },
            onDismiss = { selectedAppForRules = null }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 112.dp)
    ) {
        // Authentic centered Samsung One UI Viewing Area Header
        item(key = "header") {
            OneUiLargeHeader(
                title = "OneLock",
                subtitle = when {
                    lockedPackages.isEmpty() -> "Protect your private apps offline"
                    profiles.isNotEmpty() -> "${lockedPackages.size} ${if (lockedPackages.size == 1) "app" else "apps"} locked · ${profiles.size} ${if (profiles.size == 1) "profile" else "profiles"}"
                    else -> "${lockedPackages.size} ${if (lockedPackages.size == 1) "app" else "apps"} protected on Galaxy A34"
                },
                badge = {
                    OneUiAssetBadge(
                        iconRes = if (ajColors.isDark) R.drawable.ic_onelock_brand_dark else R.drawable.ic_onelock_brand,
                        contentDescription = "OneLock",
                        size = 56.dp
                    )
                },
                centered = true
            )
        }

        // Samsung Device Care-inspired Protection Ring Hero Card
        item(key = "device_care_card") {
            OneUiProtectionRingCard(
                scorePercent = score,
                statusTitle = when {
                    !accessibilityEnabled -> "Setup needed"
                    !batteryUnrestricted -> "Almost ready"
                    else -> "Protected"
                },
                statusSubtitle = when {
                    !accessibilityEnabled -> "Turn on Accessibility so OneLock can guard apps."
                    !batteryUnrestricted -> "Set Battery to Unrestricted for best reliability."
                    else -> "Offline protection active. No internet permission."
                },
                ringColor = ringColor,
                actionLabel = when {
                    !accessibilityEnabled -> "Fix now"
                    !batteryUnrestricted -> "Battery"
                    else -> null
                },
                onActionClick = {
                    if (!accessibilityEnabled) onOpenAccessibility() else onOpenBattery()
                }
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        // Secondary setup card for restricted settings tip if needed
        if (!accessibilityEnabled) {
            item(key = "setup_tip_card") {
                OneUiGroupedCard(modifier = Modifier.padding(bottom = 6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenGuide)
                            .padding(horizontal = 18.dp, vertical = 14.dp)
                            .testTag("banner_open_guide"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OneUiAssetBadge(
                            iconRes = R.drawable.ic_onelock_wrong_pin,
                            contentDescription = null,
                            size = 40.dp
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Restricted setting grayed out?",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Tap for 3 easy steps on One UI",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "Guide",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Quick Actions / Profiles
        item(key = "quick_profiles_label") {
            OneUiSectionLabel("Quick protection")
        }
        item(key = "quick_profiles") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ajColors.cardSurface,
                    modifier = Modifier
                        .height(48.dp)
                        .clickable(onClick = onActivateUninstallGuard)
                        .testTag("quick_uninstall_guard")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(SamsungCatEmerald),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = "Uninstall guard",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = ajColors.cardSurface,
                    modifier = Modifier
                        .height(48.dp)
                        .clickable(onClick = onActivateSamsungGuard)
                        .testTag("quick_samsung_privacy_guard")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OneUiAssetBadge(
                            iconRes = R.drawable.ic_onelock_app_locking,
                            contentDescription = null,
                            size = 24.dp
                        )
                        Text(
                            text = "Samsung privacy",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = ajColors.cardSurface,
                    modifier = Modifier
                        .height(48.dp)
                        .clickable(onClick = onLockExceptEssentials)
                        .testTag("quick_lock_except_essentials")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(SamsungCatAmber),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = "Lock except essentials",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (lockedPackages.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = ajColors.cardSurface,
                        modifier = Modifier
                            .height(48.dp)
                            .clickable { showUnlockAllDialog = true }
                            .testTag("quick_unlock_all")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SamsungCatCoral),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LockOpen,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                text = "Unlock all",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                profiles.forEach { profile ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = ajColors.cardSurface,
                        modifier = Modifier
                            .height(48.dp)
                            .clickable { profileToManage = profile }
                            .testTag("profile_chip_${profile.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bookmark,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = "${profile.name} (${profile.packages.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .height(48.dp)
                        .clickable { showSaveProfileDialog = true }
                        .testTag("save_profile_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Save profile",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Apps Section Label & Sort toggle + Borderless Samsung Search Pill
        item(key = "apps_label") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OneUiSectionLabel("Installed apps")
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ajColors.cardSubtle,
                    modifier = Modifier
                        .height(48.dp)
                        .clickable { onToggleLockedFirstSort(!lockedFirstSortEnabled) }
                        .testTag("sort_toggle_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapVert,
                            contentDescription = "Sort apps",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (lockedFirstSortEnabled) "Locked first" else "A–Z",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
        item(key = "search_bar") {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = "Search",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search apps",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.testTag("clear_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search"
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(50),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = ajColors.cardSubtle,
                    unfocusedContainerColor = ajColors.cardSubtle,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .testTag("apps_search_input")
            )
        }

        // Segmented One UI Filter Bar
        item(key = "filter_chips") {
            Surface(
                shape = RoundedCornerShape(50),
                color = ajColors.cardSubtle,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AppFilter.entries.forEach { filter ->
                        val count = when (filter) {
                            AppFilter.ALL -> apps.size
                            AppFilter.LOCKED -> apps.count { lockedPackages.contains(it.packageName) }
                            AppFilter.UNLOCKED -> apps.count { !lockedPackages.contains(it.packageName) }
                        }
                        val selected = activeFilter == filter
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (selected) ajColors.cardSurface else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clickable { activeFilter = filter }
                                .testTag("filter_chip_${filter.name.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${filter.label} · $count",
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onSurface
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

        if (isLoadingApps) {
            item(key = "loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 56.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Loading apps…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else if (filteredApps.isEmpty()) {
            item(key = "empty") {
                OneUiGroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = if (activeFilter == AppFilter.LOCKED) Icons.Rounded.Lock else Icons.Rounded.Apps,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = when {
                                searchQuery.isNotBlank() -> "No apps match \"$searchQuery\""
                                activeFilter == AppFilter.LOCKED -> "No apps locked yet"
                                else -> "No apps found"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (activeFilter == AppFilter.LOCKED) {
                                "Switch to \"All\" and toggle on any app."
                            } else {
                                "Try a different search word."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            itemsIndexed(
                items = filteredApps,
                key = { _, app -> app.packageName }
            ) { index, app ->
                val isFirst = index == 0
                val isLast = index == filteredApps.lastIndex
                val shape = RoundedCornerShape(
                    topStart = if (isFirst) 28.dp else 0.dp,
                    topEnd = if (isFirst) 28.dp else 0.dp,
                    bottomStart = if (isLast) 28.dp else 0.dp,
                    bottomEnd = if (isLast) 28.dp else 0.dp
                )
                val isLocked = lockedPackages.contains(app.packageName)
                val tempExpiryWall = tempUnlockedExpiryWallMs[app.packageName]
                val effectiveStatus = remember(app.packageName, isLocked, schedules) {
                    LockRuleEvaluator.evaluateNow(
                        packageName = app.packageName,
                        isManuallyLocked = isLocked,
                        schedules = schedules
                    )
                }
                val timingOverride = perAppRelockTimings[app.packageName]

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    shape = shape,
                    color = ajColors.cardSurface
                ) {
                    Column {
                        AppLockRow(
                            app = app,
                            isLocked = isLocked,
                            effectiveStatus = effectiveStatus,
                            timingOverride = timingOverride,
                            tempUnlockExpiryWallMs = tempExpiryWall,
                            onRowClick = { selectedAppForRules = app },
                            onToggle = { onToggleAppLock(app, it) },
                            onTempUnlock = { onTempUnlockApp(app) },
                            onRelockNow = { onRelockAppNow(app) }
                        )
                        if (!isLast) {
                            OneUiDivider(startIndentDp = 76)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppLockRow(
    app: InstalledApp,
    isLocked: Boolean,
    effectiveStatus: EffectiveLockStatus,
    timingOverride: RelockTiming?,
    tempUnlockExpiryWallMs: Long?,
    onRowClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onTempUnlock: () -> Unit,
    onRelockNow: () -> Unit
) {
    val context = LocalContext.current
    val ajColors = LocalAjColors.current
    var iconBitmap by remember(app.packageName) { mutableStateOf<ImageBitmap?>(null) }

    val remainingTempMin = remember(tempUnlockExpiryWallMs, isLocked) {
        if (!isLocked || tempUnlockExpiryWallMs == null) {
            0
        } else {
            val leftMs = tempUnlockExpiryWallMs - System.currentTimeMillis()
            if (leftMs <= 0L) 0 else kotlin.math.ceil(leftMs / 60_000.0).toInt()
        }
    }
    val hasTempUnlock = isLocked && remainingTempMin > 0

    LaunchedEffect(app.packageName) {
        iconBitmap = InstalledAppsRepository.getAppIcon(context, app.packageName)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onRowClick)
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .testTag("app_row_${app.packageName}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Authentic Samsung Galaxy squircle app icon
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(ajColors.cardSubtle),
            contentAlignment = Alignment.Center
        ) {
            val bitmap = iconBitmap
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "${app.label} icon",
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
            } else {
                Text(
                    text = app.label.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isLocked) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(17.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Locked",
                        tint = Color.White,
                        modifier = Modifier.size(10.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                AnimatedVisibility(visible = app.isSettingsApp) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = ajColors.amberSoft
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = "Recommended to lock",
                                tint = SamsungCatAmber,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "System",
                                style = MaterialTheme.typography.labelSmall,
                                color = SamsungCatAmber
                            )
                        }
                    }
                }
            }
            val overrideSuffix = if (timingOverride != null) " · ${timingOverride.label}" else ""
            Text(
                text = when {
                    hasTempUnlock -> "Unlocked · ${remainingTempMin}m left"
                    effectiveStatus.reason == EffectiveLockReason.SCHEDULE_PAUSED ->
                        "Paused · ${effectiveStatus.activeScheduleName ?: "Schedule"}$overrideSuffix"
                    effectiveStatus.reason == EffectiveLockReason.SCHEDULE_LOCK ->
                        "Scheduled · ${effectiveStatus.activeScheduleName ?: "Lock"}$overrideSuffix"
                    isLocked -> "Locked$overrideSuffix"
                    timingOverride != null -> "Unlocked · ${timingOverride.label}"
                    else -> "Unlocked"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = when {
                    hasTempUnlock -> SamsungCatAmber
                    effectiveStatus.reason == EffectiveLockReason.SCHEDULE_PAUSED -> SamsungCatEmerald
                    effectiveStatus.reason == EffectiveLockReason.SCHEDULE_LOCK -> MaterialTheme.colorScheme.primary
                    isLocked -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isLocked) {
            IconButton(
                onClick = { if (hasTempUnlock) onRelockNow() else onTempUnlock() },
                modifier = Modifier.testTag("app_temp_unlock_${app.packageName}")
            ) {
                Icon(
                    imageVector = if (hasTempUnlock) Icons.Rounded.Lock else Icons.Rounded.Timer,
                    contentDescription = if (hasTempUnlock) "Re-lock ${app.label} now" else "Unlock ${app.label} for 5 minutes",
                    tint = if (hasTempUnlock) SamsungCatAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        } else {
            Spacer(modifier = Modifier.width(8.dp))
        }

        OneUiSwitch(
            checked = isLocked,
            onCheckedChange = onToggle,
            modifier = Modifier.testTag("app_switch_${app.packageName}")
        )
    }
}
