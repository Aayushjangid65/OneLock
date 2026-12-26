package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.KeypadAlignment
import com.example.core.LockScreenStyle
import com.example.core.LockStateManager
import com.example.core.LockStore
import com.example.core.ThemeMode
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
class LockStoreAndStateTest {

    private lateinit var context: Context
    private lateinit var store: LockStore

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
        store = LockStore.getInstance(context)
    }

    @Test
    fun pinSaveAndVerify_neverStoresPlaintext() {
        store.saveNewPin("73915")
        assertTrue(store.settings.value.isPinSet)
        assertTrue(store.verifyPin("73915"))
        assertFalse(store.verifyPin("73914"))
        assertFalse(store.verifyPin("1234"))

        val prefs = context.getSharedPreferences("aj_lock_secure_prefs", Context.MODE_PRIVATE)
        val allValues = prefs.all.values.joinToString(" ")
        assertFalse("PIN must never appear in plaintext preferences", allValues.contains("73915"))
    }

    @Test
    fun appLocking_guardsOwnPackageAndSupportsBulkReplace() {
        store.setAppLocked(context.packageName, true)
        assertFalse("OneLock must never lock itself", store.isAppLocked(context.packageName))

        store.setAppLocked("com.whatsapp", true)
        assertTrue(store.isAppLocked("com.whatsapp"))

        val added = store.addLockedPackages(setOf("com.whatsapp", "com.instagram.android", context.packageName))
        assertEquals(1, added)
        assertEquals(setOf("com.whatsapp", "com.instagram.android"), store.settings.value.lockedPackages)

        store.replaceLockedPackages(setOf("com.android.settings"))
        assertEquals(setOf("com.android.settings"), store.settings.value.lockedPackages)
    }

    @Test
    fun profiles_enforceMaxSixUpdateCaseInsensitiveAndDelete() {
        for (i in 1..6) {
            assertTrue(store.saveProfile("Profile $i", setOf("com.app.$i")))
        }
        assertFalse("Should reject 7th profile", store.saveProfile("Profile 7", setOf("com.app.7")))
        assertEquals(6, store.profiles.value.size)

        assertTrue("Updating existing name should succeed", store.saveProfile("profile 1", setOf("com.app.new")))
        assertEquals(6, store.profiles.value.size)
        val updated = store.profiles.value.first { it.name.equals("profile 1", ignoreCase = true) }
        assertEquals(setOf("com.app.new"), updated.packages)

        store.deleteProfile(updated.id)
        assertEquals(5, store.profiles.value.size)
    }

    @Test
    fun attemptLogs_recordsCooldownResetsAndPrunesOlderThan7Days() {
        // Inject an 8-day-old entry directly into SharedPreferences
        val eightDaysAgo = System.currentTimeMillis() - (8L * 24L * 60L * 60L * 1000L)
        val now = System.currentTimeMillis()
        context.getSharedPreferences("aj_lock_secure_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("attempt_logs", "$eightDaysAgo|OldApp|1\n$now|RecentApp|2")
            .commit()

        // Recording a new attempt triggers readAttemptLogs(), which prunes the 8-day-old entry
        store.recordFailedPinAttempt("WhatsApp")
        val logs = store.attemptLogs.value
        assertTrue(logs.any { it.appLabel == "WhatsApp" })
        assertTrue(logs.any { it.appLabel == "RecentApp" })
        assertFalse("Entries older than 7 days must be auto-pruned", logs.any { it.appLabel == "OldApp" })

        repeat(4) { store.recordFailedPinAttempt("WhatsApp") }
        assertTrue("Cooldown must be active after 5 wrong attempts", store.getRemainingCooldownMs() > 0L)

        store.resetFailedAttempts()
        assertEquals(0L, store.getRemainingCooldownMs())
        assertEquals(0, store.settings.value.failedAttempts)
    }

    @Test
    fun settings_persistNewTogglesStylesAndSanitizeMessage() {
        assertFalse("Block screenshots must default to off", store.settings.value.flagSecureEnabled)

        store.setLockScreenMessage("Stay\nfocused\r   " + "x".repeat(80))
        assertFalse(store.settings.value.lockScreenMessage.contains("\n"))
        assertFalse(store.settings.value.lockScreenMessage.contains("\r"))
        assertEquals(LockStore.MAX_LOCK_MESSAGE_LENGTH, store.settings.value.lockScreenMessage.length)

        store.setLockScreenStyle(LockScreenStyle.EMERALD)
        store.setKeypadAlignment(KeypadAlignment.RIGHT)
        store.setRandomSongClipEnabled(true)
        store.setMindfulPauseEnabled(true)
        store.setLockOnChargingEnabled(true)
        store.setKeypadHapticsEnabled(false)
        store.setShowLockBatteryDateEnabled(false)
        store.setLockedFirstSortEnabled(false)
        store.setStrongBiometricOnlyEnabled(true)
        store.setShakeToLockEnabled(true)
        store.setLockOnPowerSaveEnabled(true)
        store.setBigClockEnabled(false)
        store.setUnlockSongDurationSeconds(30)
        store.setUnlockSongVolumePercent(150)

        val s = store.settings.value
        assertEquals(LockScreenStyle.EMERALD, s.lockScreenStyle)
        assertEquals(KeypadAlignment.RIGHT, s.keypadAlignment)
        assertTrue(s.randomSongClipEnabled)
        assertTrue(s.mindfulPauseEnabled)
        assertTrue(s.lockOnChargingEnabled)
        assertTrue(s.strongBiometricOnlyEnabled)
        assertTrue(s.shakeToLockEnabled)
        assertTrue(s.lockOnPowerSaveEnabled)
        assertFalse(s.bigClockEnabled)
        assertFalse(s.keypadHapticsEnabled)
        assertFalse(s.showLockBatteryDateEnabled)
        assertFalse(s.lockedFirstSortEnabled)
        assertEquals(30, s.unlockSongDurationSeconds)
        assertEquals(100, s.unlockSongVolumePercent)
    }

    @Test
    fun lockStateManager_handlesImmediateRelockDelayAndScreenOff() {
        store.saveNewPin("1234")
        store.setAppLocked("com.target.app", true)

        LockStateManager.markPackageUnlocked("com.target.app", relockDelayEnabled = false)
        assertTrue(LockStateManager.isPackageTemporarilyUnlocked("com.target.app", relockDelayEnabled = false))

        LockStateManager.onScreenOff(context)
        assertFalse(LockStateManager.isPackageTemporarilyUnlocked("com.target.app", relockDelayEnabled = false))
        assertFalse(LockStateManager.isMainSessionAuthenticated.value)

        LockStateManager.authenticateMainSession()
        LockStateManager.markPackageUnlocked("com.target.app", relockDelayEnabled = true)
        assertTrue(LockStateManager.isPackageTemporarilyUnlocked("com.target.app", relockDelayEnabled = true))

        LockStateManager.lockAllNow(context)
        assertFalse(LockStateManager.isPackageTemporarilyUnlocked("com.target.app", relockDelayEnabled = true))
        assertFalse(LockStateManager.isMainSessionAuthenticated.value)
    }
}
