package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.example.core.EffectiveLockReason
import com.example.core.EffectiveLockStatus
import com.example.core.InstalledApp
import com.example.core.InstalledAppsRepository
import com.example.core.LockSchedule
import com.example.core.RelockTiming
import com.example.core.ScheduleMode
import com.example.ui.components.OneUiDivider
import com.example.ui.components.OneUiSwitch
import com.example.ui.theme.LocalAjColors
import com.example.ui.theme.SamsungCatAmber
import com.example.ui.theme.SamsungCatEmerald

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRulesBottomSheet(
    app: InstalledApp,
    isManuallyLocked: Boolean,
    effectiveStatus: EffectiveLockStatus,
    globalRelockTiming: RelockTiming,
    overrideRelockTiming: RelockTiming?,
    tempUnlockRemainingMinutes: Int,
    relatedSchedules: List<LockSchedule>,
    onToggleLock: (Boolean) -> Unit,
    onSelectRelockTiming: (RelockTiming?) -> Unit,
    onTempUnlockFiveMin: () -> Unit,
    onRelockNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val ajColors = LocalAjColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var iconBitmap by remember(app.packageName) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(app.packageName) {
        iconBitmap = InstalledAppsRepository.getAppIcon(context, app.packageName)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ajColors.cardSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            // App Header + Master Lock Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(ajColors.cardSubtle),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = iconBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = "${app.label} icon",
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                    } else {
                        Text(
                            text = app.label.take(1).uppercase(),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when (effectiveStatus.reason) {
                            EffectiveLockReason.SCHEDULE_PAUSED -> "Paused by ${effectiveStatus.activeScheduleName ?: "schedule"}"
                            EffectiveLockReason.SCHEDULE_LOCK -> "Locked by ${effectiveStatus.activeScheduleName ?: "schedule"}"
                            EffectiveLockReason.MANUAL_LOCK -> if (tempUnlockRemainingMinutes > 0) {
                                "Unlocked · ${tempUnlockRemainingMinutes}m left"
                            } else {
                                "Locked"
                            }
                            EffectiveLockReason.UNLOCKED -> "Unlocked"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = when (effectiveStatus.reason) {
                            EffectiveLockReason.SCHEDULE_PAUSED -> SamsungCatEmerald
                            EffectiveLockReason.SCHEDULE_LOCK -> MaterialTheme.colorScheme.primary
                            EffectiveLockReason.MANUAL_LOCK -> if (tempUnlockRemainingMinutes > 0) {
                                SamsungCatAmber
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                            EffectiveLockReason.UNLOCKED -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                OneUiSwitch(
                    checked = isManuallyLocked,
                    onCheckedChange = onToggleLock,
                    modifier = Modifier.testTag("sheet_app_lock_switch")
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
            OneUiDivider(startIndentDp = 0)
            Spacer(modifier = Modifier.height(18.dp))

            // Per-app re-lock timing override
            Text(
                text = "Re-lock timing for this app",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (overrideRelockTiming == null) {
                    "Using global default (${globalRelockTiming.label}). Leaving triggers the timer; internal screens stay unlocked."
                } else {
                    "Custom override: ${overrideRelockTiming.description}"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val usingDefault = overrideRelockTiming == null
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (usingDefault) MaterialTheme.colorScheme.primary else ajColors.cardSubtle,
                    modifier = Modifier
                        .height(48.dp)
                        .clickable { onSelectRelockTiming(null) }
                        .testTag("sheet_timing_default")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Default (${globalRelockTiming.label})",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (usingDefault) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (usingDefault) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                RelockTiming.entries.forEach { timing ->
                    val selected = overrideRelockTiming == timing
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (selected) MaterialTheme.colorScheme.primary else ajColors.cardSubtle,
                        modifier = Modifier
                            .height(48.dp)
                            .clickable { onSelectRelockTiming(timing) }
                            .testTag("sheet_timing_${timing.name.lowercase()}")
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

            // Quick 5-minute temporary unlock when app is effectively locked or manually locked
            if (isManuallyLocked || effectiveStatus.isLocked) {
                Spacer(modifier = Modifier.height(18.dp))
                val hasTempUnlock = tempUnlockRemainingMinutes > 0
                OutlinedButton(
                    onClick = {
                        if (hasTempUnlock) onRelockNow() else onTempUnlockFiveMin()
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("sheet_temp_unlock_button")
                ) {
                    Icon(
                        imageVector = if (hasTempUnlock) Icons.Rounded.Lock else Icons.Rounded.Timer,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (hasTempUnlock) {
                            "Re-lock now ($tempUnlockRemainingMinutes min left)"
                        } else {
                            "Unlock for 5 minutes"
                        }
                    )
                }
            }

            // Schedules affecting this app
            if (relatedSchedules.isNotEmpty()) {
                Spacer(modifier = Modifier.height(18.dp))
                OneUiDivider(startIndentDp = 0)
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Schedules affecting this app",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    relatedSchedules.forEach { schedule ->
                        val isPause = schedule.mode == ScheduleMode.UNLOCK_DURING
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isPause) ajColors.emeraldSoft.copy(alpha = 0.7f) else ajColors.cardSubtle,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = if (isPause) SamsungCatEmerald else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = schedule.name,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${schedule.mode.label} · ${schedule.formatWindow()} · ${schedule.formatDaysSummary()}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
