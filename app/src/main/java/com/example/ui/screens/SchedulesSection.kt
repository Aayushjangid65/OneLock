package com.example.ui.screens

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.InstalledApp
import com.example.core.LockSchedule
import com.example.core.LockStore
import com.example.core.ScheduleMode
import com.example.ui.components.OneUiDivider
import com.example.ui.components.OneUiGroupedCard
import com.example.ui.components.OneUiIconBadge
import com.example.ui.components.OneUiSwitch
import com.example.ui.theme.LocalAjColors
import com.example.ui.theme.SamsungCatBlue
import com.example.ui.theme.SamsungCatEmerald
import com.example.ui.theme.SamsungCatIndigo
import java.util.UUID

@Composable
fun SchedulesCard(
    schedules: List<LockSchedule>,
    onToggleSchedule: (String, Boolean) -> Unit,
    onEditSchedule: (LockSchedule) -> Unit,
    onAddSchedule: () -> Unit
) {
    val ajColors = LocalAjColors.current

    OneUiGroupedCard {
        if (schedules.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OneUiIconBadge(
                    icon = Icons.Rounded.Schedule,
                    containerColor = SamsungCatIndigo,
                    iconTint = Color.White
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "No schedules yet",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Add Bedtime locks or Work/Lunch pauses",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            schedules.forEach { schedule ->
                val isPause = schedule.mode == ScheduleMode.UNLOCK_DURING
                val appSummary = when {
                    isPause && schedule.packages.isEmpty() -> "All locked apps"
                    schedule.packages.isEmpty() -> "No apps picked"
                    schedule.packages.size == 1 -> "1 app"
                    else -> "${schedule.packages.size} apps"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEditSchedule(schedule) }
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                        .testTag("schedule_row_${schedule.id}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OneUiIconBadge(
                        icon = if (isPause) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        containerColor = if (isPause) SamsungCatEmerald else SamsungCatBlue,
                        iconTint = Color.White
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = schedule.name,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isPause) ajColors.emeraldSoft else MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = schedule.mode.shortLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isPause) SamsungCatEmerald else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "${schedule.formatWindow()} · ${schedule.formatDaysSummary()} · $appSummary",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    OneUiSwitch(
                        checked = schedule.enabled,
                        onCheckedChange = { onToggleSchedule(schedule.id, it) },
                        modifier = Modifier.testTag("schedule_switch_${schedule.id}")
                    )
                }
                OneUiDivider()
            }
        }

        if (schedules.isEmpty()) {
            OneUiDivider()
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = schedules.size < LockStore.MAX_SCHEDULES, onClick = onAddSchedule)
                .padding(horizontal = 18.dp, vertical = 14.dp)
                .testTag("add_schedule_button"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (schedules.size >= LockStore.MAX_SCHEDULES) {
                        "Maximum ${LockStore.MAX_SCHEDULES} schedules reached"
                    } else {
                        "Add schedule"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                    color = if (schedules.size >= LockStore.MAX_SCHEDULES) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
                Text(
                    text = "Lock during or pause locking during set hours",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun ScheduleEditorDialog(
    existing: LockSchedule?,
    installedApps: List<InstalledApp>,
    onSave: (LockSchedule) -> Unit,
    onDelete: ((String) -> Unit)?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val ajColors = LocalAjColors.current

    var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
    var mode by remember(existing) { mutableStateOf(existing?.mode ?: ScheduleMode.LOCK_DURING) }
    var startMinutes by remember(existing) { mutableIntStateOf(existing?.startMinuteOfDay ?: 22 * 60) }
    var endMinutes by remember(existing) { mutableIntStateOf(existing?.endMinuteOfDay ?: 7 * 60) }
    var selectedDays by remember(existing) { mutableStateOf(existing?.daysOfWeek ?: LockSchedule.ALL_DAYS_ISO) }
    var selectedPackages by remember(existing) { mutableStateOf(existing?.packages ?: emptySet()) }
    var appQuery by remember { mutableStateOf("") }
    var showAppPicker by remember { mutableStateOf(false) }

    val canSave = name.trim().isNotEmpty() &&
        selectedDays.isNotEmpty() &&
        (mode == ScheduleMode.UNLOCK_DURING || selectedPackages.isNotEmpty())

    if (showAppPicker) {
        ScheduleAppPickerDialog(
            installedApps = installedApps,
            mode = mode,
            initialSelection = selectedPackages,
            query = appQuery,
            onQueryChange = { appQuery = it },
            onConfirm = { picked ->
                selectedPackages = picked
                showAppPicker = false
            },
            onDismiss = { showAppPicker = false }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = ajColors.cardSurface,
        title = {
            Text(
                text = if (existing == null) "New schedule" else "Edit schedule",
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= LockStore.MAX_SCHEDULE_NAME_LENGTH) name = it },
                    label = { Text("Schedule name") },
                    placeholder = { Text("e.g. Bedtime, Work hours") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("schedule_name_input")
                )

                // Mode toggle
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ajColors.cardSubtle,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ScheduleMode.entries.forEach { m ->
                            val selected = mode == m
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (selected) ajColors.cardSurface else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clickable { mode = m }
                                    .testTag("schedule_mode_${m.name.lowercase()}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = m.label,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) {
                                            if (m == ScheduleMode.UNLOCK_DURING) SamsungCatEmerald else MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                Text(
                    text = mode.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Start & End time pickers
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ajColors.cardSubtle,
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp)
                            .clickable {
                                TimePickerDialog(
                                    context,
                                    { _, h, min -> startMinutes = h * 60 + min },
                                    startMinutes / 60,
                                    startMinutes % 60,
                                    false
                                ).show()
                            }
                            .testTag("schedule_start_time")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "Starts",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = LockSchedule.formatMinuteOfDay(startMinutes),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ajColors.cardSubtle,
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp)
                            .clickable {
                                TimePickerDialog(
                                    context,
                                    { _, h, min -> endMinutes = h * 60 + min },
                                    endMinutes / 60,
                                    endMinutes % 60,
                                    false
                                ).show()
                            }
                            .testTag("schedule_end_time")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "Ends",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = LockSchedule.formatMinuteOfDay(endMinutes),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Day-of-week chips
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Days",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        LockSchedule.DAY_INITIALS.forEach { (dayIso, initial) ->
                            val active = selectedDays.contains(dayIso)
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (active) MaterialTheme.colorScheme.primary else ajColors.cardSubtle)
                                    .clickable {
                                        selectedDays = if (active && selectedDays.size > 1) {
                                            selectedDays - dayIso
                                        } else {
                                            selectedDays + dayIso
                                        }
                                    }
                                    .testTag("schedule_day_$dayIso"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = initial,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "Every day" to LockSchedule.ALL_DAYS_ISO,
                            "Weekdays" to LockSchedule.WEEKDAYS_ISO,
                            "Weekends" to LockSchedule.WEEKENDS_ISO
                        ).forEach { (label, days) ->
                            val matched = selectedDays == days
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (matched) MaterialTheme.colorScheme.primaryContainer else ajColors.cardSubtle,
                                modifier = Modifier
                                    .height(34.dp)
                                    .clickable { selectedDays = days }
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (matched) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (matched) {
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

                // Apps selector row
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ajColors.cardSubtle,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAppPicker = true }
                        .testTag("schedule_pick_apps_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Apps",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when {
                                    mode == ScheduleMode.UNLOCK_DURING && selectedPackages.isEmpty() ->
                                        "All locked apps (tap to choose specific)"
                                    selectedPackages.isEmpty() -> "Tap to pick at least 1 app"
                                    selectedPackages.size == 1 -> "1 app selected"
                                    else -> "${selectedPackages.size} apps selected"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (mode == ScheduleMode.LOCK_DURING && selectedPackages.isEmpty()) {
                                    ajColors.coral
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Text(
                            text = "Choose",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    onSave(
                        LockSchedule(
                            id = existing?.id ?: UUID.randomUUID().toString(),
                            name = name.trim(),
                            enabled = existing?.enabled ?: true,
                            mode = mode,
                            startMinuteOfDay = startMinutes,
                            endMinuteOfDay = endMinutes,
                            daysOfWeek = selectedDays,
                            packages = selectedPackages
                        )
                    )
                },
                modifier = Modifier.testTag("schedule_save_button")
            ) {
                Text("Save", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            Row {
                if (existing != null && onDelete != null) {
                    TextButton(
                        onClick = { onDelete(existing.id) },
                        modifier = Modifier.testTag("schedule_delete_button")
                    ) {
                        Text("Delete", color = ajColors.coral)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}

@Composable
private fun ScheduleAppPickerDialog(
    installedApps: List<InstalledApp>,
    mode: ScheduleMode,
    initialSelection: Set<String>,
    query: String,
    onQueryChange: (String) -> Unit,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val ajColors = LocalAjColors.current
    var draftSelection by remember(initialSelection) { mutableStateOf(initialSelection) }

    val filtered = remember(installedApps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) installedApps else installedApps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = ajColors.cardSurface,
        title = {
            Text(
                text = if (mode == ScheduleMode.UNLOCK_DURING) "Apps to pause" else "Apps to lock",
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Search apps") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth()
                )
                if (mode == ScheduleMode.UNLOCK_DURING) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = { draftSelection = emptySet() },
                        modifier = Modifier.align(Alignment.Start)
                    ) {
                        if (draftSelection.isEmpty()) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text("Apply to all locked apps")
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        val checked = draftSelection.contains(app.packageName)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    draftSelection = if (checked) {
                                        draftSelection - app.packageName
                                    } else {
                                        draftSelection + app.packageName
                                    }
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    draftSelection = if (isChecked) {
                                        draftSelection + app.packageName
                                    } else {
                                        draftSelection - app.packageName
                                    }
                                }
                            )
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(draftSelection) }) {
                Text("Done (${draftSelection.size})", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
