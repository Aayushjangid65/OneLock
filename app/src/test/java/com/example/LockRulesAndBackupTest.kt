package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.BackupDecryptResult
import com.example.core.BackupManager
import com.example.core.EffectiveLockReason
import com.example.core.LockRuleEvaluator
import com.example.core.LockSchedule
import com.example.core.LockScreenStyle
import com.example.core.LockStateManager
import com.example.core.LockStore
import com.example.core.RelockTiming
import com.example.core.ScheduleMode
import com.example.core.ThemeMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LockRulesAndBackupTest {

    private lateinit var context: Context
    private lateinit var store: LockStore
    private var fakeElapsedMs = 20_000L
    private var fakeWallMs = 1_700_000_000_000L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("aj_lock_secure_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        val field = LockStore::class.java.getDeclaredField("instance")
        field.isAccessible = true
        field.set(null, null)
        LockStateManager.resetForTests()
        fakeElapsedMs = 20_000L
        fakeWallMs = 1_700_000_000_000L
        LockStateManager.elapsedRealtimeProvider = { fakeElapsedMs }
        LockStateManager.wallTimeProvider = { fakeWallMs }
        store = LockStore.getInstance(context)
    }

    @After
    fun tearDown() {
        LockStateManager.resetForTests()
    }

    @Test
    fun overnightSchedule_locksCorrectlyAcrossMidnight() {
        val bedtime = LockSchedule(
            id = "bedtime",
            name = "Bedtime",
            enabled = true,
            mode = ScheduleMode.LOCK_DURING,
            startMinuteOfDay = 22 * 60, // 10:00 PM
            endMinuteOfDay = 7 * 60,    // 7:00 AM
            daysOfWeek = setOf(1),      // Monday night -> Tuesday morning
            packages = setOf("com.instagram.android")
        )

        // Monday 10:30 PM -> active
        assertTrue(bedtime.isActiveAt(dayOfWeekIso = 1, minuteOfDay = 22 * 60 + 30))
        // Tuesday 6:15 AM -> active (started on Monday night)
        assertTrue(bedtime.isActiveAt(dayOfWeekIso = 2, minuteOfDay = 6 * 60 + 15))
        // Tuesday 7:00 AM -> ended
        assertFalse(bedtime.isActiveAt(dayOfWeekIso = 2, minuteOfDay = 7 * 60))
        // Tuesday 10:30 PM -> inactive (only Monday nights)
        assertFalse(bedtime.isActiveAt(dayOfWeekIso = 2, minuteOfDay = 22 * 60 + 30))
    }

    @Test
    fun unlockDuringSchedule_pausesManualLock() {
        val lunchBreak = LockSchedule(
            id = "lunch",
            name = "Lunch",
            enabled = true,
            mode = ScheduleMode.UNLOCK_DURING,
            startMinuteOfDay = 12 * 60,
            endMinuteOfDay = 13 * 60,
            daysOfWeek = LockSchedule.WEEKDAYS_ISO,
            packages = emptySet() // all locked apps
        )

        val duringLunch = LockRuleEvaluator.evaluate(
            packageName = "com.whatsapp",
            isManuallyLocked = true,
            schedules = listOf(lunchBreak),
            dayOfWeekIso = 3, // Wednesday
            minuteOfDay = 12 * 60 + 30
        )
        assertFalse(duringLunch.isLocked)
        assertEquals(EffectiveLockReason.SCHEDULE_PAUSED, duringLunch.reason)
        assertEquals("Lunch", duringLunch.activeScheduleName)

        val afterLunch = LockRuleEvaluator.evaluate(
            packageName = "com.whatsapp",
            isManuallyLocked = true,
            schedules = listOf(lunchBreak),
            dayOfWeekIso = 3,
            minuteOfDay = 13 * 60 + 5
        )
        assertTrue(afterLunch.isLocked)
        assertEquals(EffectiveLockReason.MANUAL_LOCK, afterLunch.reason)
    }

    @Test
    fun perAppRelockTimingOverride_takesPrecedenceOverGlobal() {
        store.saveNewPin("4826")
        store.setRelockTiming(RelockTiming.ONE_MINUTE)
        store.setAppLocked("com.instagram.android", true)
        store.setPerAppRelockTiming("com.instagram.android", RelockTiming.FIVE_MINUTES)

        assertEquals(RelockTiming.FIVE_MINUTES, store.effectiveRelockTiming("com.instagram.android"))
        assertEquals(RelockTiming.ONE_MINUTE, store.effectiveRelockTiming("com.whatsapp"))

        LockStateManager.markPackageUnlocked("com.instagram.android", store.effectiveRelockTiming("com.instagram.android"), store)
        // Leave Instagram for Chrome -> starts 5-minute grace period (NOT global 1 min)
        LockStateManager.onForegroundPackageChanged(context, "com.android.chrome", store, emptySet())

        // Advance 2 minutes -> Instagram must still be unlocked!
        fakeElapsedMs += 2 * 60_000L
        fakeWallMs += 2 * 60_000L
        assertTrue(
            LockStateManager.isPackageUnlocked(
                "com.instagram.android",
                store.effectiveRelockTiming("com.instagram.android"),
                store
            )
        )

        // Advance past 5 minutes -> now expired
        fakeElapsedMs += 4 * 60_000L
        fakeWallMs += 4 * 60_000L
        assertFalse(
            LockStateManager.isPackageUnlocked(
                "com.instagram.android",
                store.effectiveRelockTiming("com.instagram.android"),
                store
            )
        )
    }

    @Test
    fun encryptedBackup_roundTripRestoresDataWithoutTouchingPin() {
        store.saveNewPin("90210")
        store.setAppLocked("com.instagram.android", true)
        store.setAppLocked("com.whatsapp", true)
        store.setPerAppRelockTiming("com.instagram.android", RelockTiming.SCREEN_OFF_ONLY)
        store.setThemeMode(ThemeMode.DARK)
        store.setLockScreenStyle(LockScreenStyle.AMOLED)
        store.setLockScreenMessage("Ask before opening")
        store.saveProfile("Social", setOf("com.instagram.android"))
        store.upsertSchedule(
            LockSchedule(
                id = "night",
                name = "Bedtime",
                enabled = true,
                mode = ScheduleMode.LOCK_DURING,
                startMinuteOfDay = 23 * 60,
                endMinuteOfDay = 6 * 60,
                daysOfWeek = LockSchedule.ALL_DAYS_ISO,
                packages = setOf("com.instagram.android")
            )
        )

        val encrypted = BackupManager.exportEncrypted(
            settings = store.settings.value,
            profiles = store.profiles.value,
            passphrase = "strong-backup-pass",
            selfPackageName = context.packageName
        )

        // Ensure raw backup does not expose plaintext app names or PIN
        val envelopeText = String(encrypted, Charsets.UTF_8)
        assertFalse(envelopeText.contains("com.instagram.android"))
        assertFalse(envelopeText.contains("90210"))
        assertFalse(envelopeText.contains("Ask before opening"))

        // Wrong passphrase must fail cleanly
        val badResult = BackupManager.importEncrypted(encrypted, "wrong-pass", context.packageName)
        assertTrue(badResult is BackupDecryptResult.Error)

        // Tampered ciphertext must fail GCM authentication cleanly
        val tampered = encrypted.copyOf()
        val mid = tampered.size / 2
        tampered[mid] = if (tampered[mid] == 'A'.code.toByte()) 'B'.code.toByte() else 'A'.code.toByte()
        val tamperResult = BackupManager.importEncrypted(tampered, "strong-backup-pass", context.packageName)
        assertTrue(tamperResult is BackupDecryptResult.Error)

        // Oversized input must fail before parsing
        val oversized = ByteArray(BackupManager.MAX_BACKUP_BYTES + 1)
        val sizeResult = BackupManager.importEncrypted(oversized, "strong-backup-pass", context.packageName)
        assertTrue(sizeResult is BackupDecryptResult.Error)

        // Valid import after changing local data & PIN -> restores data while preserving NEW PIN!
        store.saveNewPin("55555")
        store.replaceLockedPackages(emptySet())
        store.deleteSchedule("night")

        val okResult = BackupManager.importEncrypted(encrypted, "strong-backup-pass", context.packageName)
        assertTrue(okResult is BackupDecryptResult.Success)
        val data = (okResult as BackupDecryptResult.Success).data
        store.applyRestoredBackup(data)

        assertTrue("Current PIN must be preserved on restore", store.verifyPin("55555"))
        assertFalse("Old PIN must not be restored", store.verifyPin("90210"))
        assertTrue(store.isAppLocked("com.instagram.android"))
        assertTrue(store.isAppLocked("com.whatsapp"))
        assertEquals(RelockTiming.SCREEN_OFF_ONLY, store.effectiveRelockTiming("com.instagram.android"))
        assertEquals(ThemeMode.DARK, store.settings.value.themeMode)
        assertEquals(LockScreenStyle.AMOLED, store.settings.value.lockScreenStyle)
        assertEquals("Ask before opening", store.settings.value.lockScreenMessage)
        assertEquals(1, store.settings.value.schedules.size)
        assertEquals("Bedtime", store.settings.value.schedules.first().name)
        assertEquals(1, store.profiles.value.size)
    }

    @Test
    fun updateProfile_renamesAndReplacesAppsAndBlocksDuplicates() {
        assertTrue(store.saveProfile("Work", setOf("com.slack")))
        assertTrue(store.saveProfile("Sleep", setOf("com.instagram.android")))
        val workId = store.profiles.value.first { it.name == "Work" }.id

        // Duplicate name with another profile must be rejected
        assertFalse(store.updateProfile(workId, "sleep", setOf("com.whatsapp")))

        // Rename and replace apps with current set
        assertTrue(store.updateProfile(workId, "Focus", setOf("com.whatsapp", "com.youtube")))
        val updated = store.profiles.value.first { it.id == workId }
        assertEquals("Focus", updated.name)
        assertEquals(setOf("com.whatsapp", "com.youtube"), updated.packages)
    }

    @Test
    fun hideAppNameAndScheduleEndMinute_workAndBackupProperly() {
        store.setHideAppNameOnLockScreenEnabled(true)
        assertTrue(store.settings.value.hideAppNameOnLockScreenEnabled)

        val bedtime = LockSchedule(
            id = "bedtime",
            name = "Bedtime",
            enabled = true,
            mode = ScheduleMode.LOCK_DURING,
            startMinuteOfDay = 22 * 60,
            endMinuteOfDay = 7 * 60,
            daysOfWeek = LockSchedule.ALL_DAYS_ISO,
            packages = setOf("com.instagram.android")
        )
        val status = LockRuleEvaluator.evaluate(
            packageName = "com.instagram.android",
            isManuallyLocked = false,
            schedules = listOf(bedtime),
            dayOfWeekIso = 1,
            minuteOfDay = 22 * 60 + 15
        )
        assertEquals(EffectiveLockReason.SCHEDULE_LOCK, status.reason)
        assertEquals(7 * 60, status.activeScheduleEndMinute)
        assertEquals("until 7:00 AM", bedtime.formatUntil())

        val encrypted = BackupManager.exportEncrypted(
            settings = store.settings.value,
            profiles = store.profiles.value,
            passphrase = "backup-password",
            selfPackageName = context.packageName
        )
        store.setHideAppNameOnLockScreenEnabled(false)
        val result = BackupManager.importEncrypted(encrypted, "backup-password", context.packageName)
        assertTrue(result is BackupDecryptResult.Success)
        store.applyRestoredBackup((result as BackupDecryptResult.Success).data)
        assertTrue(store.settings.value.hideAppNameOnLockScreenEnabled)
    }
}
