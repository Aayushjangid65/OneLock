package com.example.core

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

enum class ScheduleMode(val label: String, val shortLabel: String, val description: String) {
    LOCK_DURING(
        label = "Lock during",
        shortLabel = "Lock",
        description = "Lock selected apps during this time window"
    ),
    UNLOCK_DURING(
        label = "Unlock during",
        shortLabel = "Pause",
        description = "Pause locking during this time window"
    )
}

/**
 * Time-based locking rule. Days use ISO numbering: 1 = Monday .. 7 = Sunday.
 * Overnight windows (startMinuteOfDay > endMinuteOfDay) are handled natively.
 */
data class LockSchedule(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
    val mode: ScheduleMode = ScheduleMode.LOCK_DURING,
    val startMinuteOfDay: Int = 22 * 60,
    val endMinuteOfDay: Int = 7 * 60,
    val daysOfWeek: Set<Int> = ALL_DAYS_ISO,
    val packages: Set<String> = emptySet()
) {
    fun isActiveAt(dayOfWeekIso: Int, minuteOfDay: Int): Boolean {
        if (!enabled) return false
        if (daysOfWeek.isEmpty()) return false
        val start = startMinuteOfDay.coerceIn(0, 1439)
        val end = endMinuteOfDay.coerceIn(0, 1439)
        val minute = minuteOfDay.coerceIn(0, 1439)

        return when {
            start == end -> daysOfWeek.contains(dayOfWeekIso)
            start < end -> daysOfWeek.contains(dayOfWeekIso) && minute in start until end
            else -> {
                val yesterdayIso = if (dayOfWeekIso == 1) 7 else dayOfWeekIso - 1
                (daysOfWeek.contains(dayOfWeekIso) && minute >= start) ||
                    (daysOfWeek.contains(yesterdayIso) && minute < end)
            }
        }
    }

    fun appliesToPackage(packageName: String): Boolean {
        return when (mode) {
            ScheduleMode.UNLOCK_DURING -> packages.isEmpty() || packages.contains(packageName)
            ScheduleMode.LOCK_DURING -> packages.contains(packageName)
        }
    }

    fun formatWindow(): String {
        return "${formatMinuteOfDay(startMinuteOfDay)} – ${formatMinuteOfDay(endMinuteOfDay)}"
    }

    fun formatUntil(): String {
        return "until ${formatMinuteOfDay(endMinuteOfDay)}"
    }

    fun formatDaysSummary(): String {
        return when {
            daysOfWeek == ALL_DAYS_ISO -> "Every day"
            daysOfWeek == WEEKDAYS_ISO -> "Weekdays"
            daysOfWeek == WEEKENDS_ISO -> "Weekends"
            daysOfWeek.isEmpty() -> "No days"
            else -> DAY_LABELS_SHORT
                .filter { daysOfWeek.contains(it.first) }
                .joinToString(", ") { it.second }
        }
    }

    fun toJsonObject(): JSONObject {
        return JSONObject().apply {
            put("id", id)
            put("name", name)
            put("enabled", enabled)
            put("mode", mode.name)
            put("start", startMinuteOfDay.coerceIn(0, 1439))
            put("end", endMinuteOfDay.coerceIn(0, 1439))
            put("days", JSONArray(daysOfWeek.filter { it in 1..7 }.sorted()))
            put("packages", JSONArray(packages.filter { it.isNotBlank() }.sorted()))
        }
    }

    companion object {
        val ALL_DAYS_ISO: Set<Int> = setOf(1, 2, 3, 4, 5, 6, 7)
        val WEEKDAYS_ISO: Set<Int> = setOf(1, 2, 3, 4, 5)
        val WEEKENDS_ISO: Set<Int> = setOf(6, 7)
        val DAY_LABELS_SHORT: List<Pair<Int, String>> = listOf(
            1 to "Mon",
            2 to "Tue",
            3 to "Wed",
            4 to "Thu",
            5 to "Fri",
            6 to "Sat",
            7 to "Sun"
        )
        val DAY_INITIALS: List<Pair<Int, String>> = listOf(
            1 to "M",
            2 to "T",
            3 to "W",
            4 to "T",
            5 to "F",
            6 to "S",
            7 to "S"
        )

        fun formatMinuteOfDay(totalMinutes: Int): String {
            val safe = totalMinutes.coerceIn(0, 1439)
            val hour24 = safe / 60
            val minute = safe % 60
            val amPm = if (hour24 < 12) "AM" else "PM"
            val hour12 = when {
                hour24 == 0 -> 12
                hour24 > 12 -> hour24 - 12
                else -> hour24
            }
            return String.format(Locale.getDefault(), "%d:%02d %s", hour12, minute, amPm)
        }

        fun fromJsonObject(obj: JSONObject, selfPackageName: String): LockSchedule? {
            val id = obj.optString("id", "").trim().take(64)
            val name = obj.optString("name", "").trim().take(LockStore.MAX_SCHEDULE_NAME_LENGTH)
            if (id.isEmpty() || name.isEmpty()) return null
            val modeName = obj.optString("mode", ScheduleMode.LOCK_DURING.name)
            val mode = ScheduleMode.entries.firstOrNull { it.name == modeName } ?: ScheduleMode.LOCK_DURING
            val start = obj.optInt("start", 22 * 60).coerceIn(0, 1439)
            val end = obj.optInt("end", 7 * 60).coerceIn(0, 1439)
            val daysArray = obj.optJSONArray("days")
            val days = buildSet {
                if (daysArray != null) {
                    for (i in 0 until daysArray.length()) {
                        val d = daysArray.optInt(i, -1)
                        if (d in 1..7) add(d)
                    }
                }
            }.ifEmpty { ALL_DAYS_ISO }

            val pkgsArray = obj.optJSONArray("packages")
            val pkgs = buildSet {
                if (pkgsArray != null) {
                    for (i in 0 until pkgsArray.length()) {
                        val pkg = pkgsArray.optString(i, "").trim()
                        if (pkg.isNotEmpty() && pkg != selfPackageName) add(pkg)
                    }
                }
            }

            return LockSchedule(
                id = id,
                name = name,
                enabled = obj.optBoolean("enabled", true),
                mode = mode,
                startMinuteOfDay = start,
                endMinuteOfDay = end,
                daysOfWeek = days,
                packages = pkgs
            )
        }
    }
}

enum class EffectiveLockReason {
    UNLOCKED,
    MANUAL_LOCK,
    SCHEDULE_LOCK,
    SCHEDULE_PAUSED
}

data class EffectiveLockStatus(
    val isLocked: Boolean,
    val reason: EffectiveLockReason,
    val activeScheduleName: String? = null,
    val activeScheduleEndMinute: Int? = null
)

object LockRuleEvaluator {

    fun currentDayAndMinute(nowMillis: Long = System.currentTimeMillis()): Pair<Int, Int> {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val isoDay = when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 1
        }
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return isoDay to minuteOfDay
    }

    /**
     * Precedence:
     * 1. Active UNLOCK_DURING schedule covering this package pauses locking.
     * 2. Manual lock keeps the package locked.
     * 3. Active LOCK_DURING schedule covering this package locks it.
     * 4. Otherwise unlocked.
     */
    fun evaluate(
        packageName: String,
        isManuallyLocked: Boolean,
        schedules: List<LockSchedule>,
        dayOfWeekIso: Int,
        minuteOfDay: Int
    ): EffectiveLockStatus {
        val pausingSchedule = schedules.firstOrNull {
            it.enabled &&
                it.mode == ScheduleMode.UNLOCK_DURING &&
                it.isActiveAt(dayOfWeekIso, minuteOfDay) &&
                it.appliesToPackage(packageName)
        }
        if (pausingSchedule != null) {
            return EffectiveLockStatus(
                isLocked = false,
                reason = EffectiveLockReason.SCHEDULE_PAUSED,
                activeScheduleName = pausingSchedule.name,
                activeScheduleEndMinute = pausingSchedule.endMinuteOfDay
            )
        }

        if (isManuallyLocked) {
            return EffectiveLockStatus(
                isLocked = true,
                reason = EffectiveLockReason.MANUAL_LOCK
            )
        }

        val lockingSchedule = schedules.firstOrNull {
            it.enabled &&
                it.mode == ScheduleMode.LOCK_DURING &&
                it.isActiveAt(dayOfWeekIso, minuteOfDay) &&
                it.appliesToPackage(packageName)
        }
        if (lockingSchedule != null) {
            return EffectiveLockStatus(
                isLocked = true,
                reason = EffectiveLockReason.SCHEDULE_LOCK,
                activeScheduleName = lockingSchedule.name,
                activeScheduleEndMinute = lockingSchedule.endMinuteOfDay
            )
        }

        return EffectiveLockStatus(
            isLocked = false,
            reason = EffectiveLockReason.UNLOCKED
        )
    }

    fun evaluateNow(
        packageName: String,
        isManuallyLocked: Boolean,
        schedules: List<LockSchedule>,
        nowMillis: Long = System.currentTimeMillis()
    ): EffectiveLockStatus {
        val (dayIso, minute) = currentDayAndMinute(nowMillis)
        return evaluate(packageName, isManuallyLocked, schedules, dayIso, minute)
    }

    fun effectiveRelockTiming(
        packageName: String,
        globalTiming: RelockTiming,
        perAppOverrides: Map<String, RelockTiming>
    ): RelockTiming {
        return perAppOverrides[packageName] ?: globalTiming
    }
}
