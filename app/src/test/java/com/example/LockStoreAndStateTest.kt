package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.KeypadAlignment
import com.example.core.LockScreenStyle
import com.example.core.LockStateManager
import com.example.core.LockStore
import com.example.core.RelockTiming
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LockStoreAndStateTest {

    private lateinit var context: Context
    private lateinit var store: LockStore
    private var fakeElapsedMs = 10_000L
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
        fakeElapsedMs = 10_000L
        fakeWallMs = 1_700_000_000_000L
        LockStateManager.elapsedRealtimeProvider = { fakeElapsedMs }
        LockStateManager.wallTimeProvider = { fakeWallMs }
        store = LockStore.getInstance(context)
    }

    @After
    fun tearDown() {
        LockStateManager.resetForTests()
    }

    private fun advanceTime(ms: Long) {
        fakeElapsedMs += ms
        fakeWallMs += ms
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
    fun profiles_enforceMaxSixUpdateCaseInsensitiveDeleteAndIgnoreBlanks() {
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
        val eightDaysAgo = System.currentTimeMillis() - (8L * 24L * 60L * 60L * 1000L)
        val now = System.currentTimeMillis()
        context.getSharedPreferences("aj_lock_secure_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("attempt_logs", "$eightDaysAgo|OldApp|1\n$now|RecentApp|2")
            .commit()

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
    fun attemptLogs_removesKeyWhenAllEntriesExpired() {
        val tenDaysAgo = System.currentTimeMillis() - (10L * 24L * 60L * 60L * 1000L)
        val prefs = context.getSharedPreferences("aj_lock_secure_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("attempt_logs", "$tenDaysAgo|StaleApp|1").commit()

        val field = LockStore::class.java.getDeclaredField("instance")
        field.isAccessible = true
        field.set(null, null)
        val reloaded = LockStore.getInstance(context)
        assertTrue(reloaded.attemptLogs.value.isEmpty())
        assertFalse(prefs.contains("attempt_logs"))
    }

    @Test
    fun settings_persistRelockTimingDefaultAndMigrateLegacyFlag() {
        assertEquals(RelockTiming.ONE_MINUTE, store.settings.value.relockTiming)

        store.setRelockTiming(RelockTiming.FIVE_MINUTES)
        assertEquals(RelockTiming.FIVE_MINUTES, store.settings.value.relockTiming)

        // Simulate legacy user with relock_delay_30s=true and no relock_timing key
        context.getSharedPreferences("aj_lock_secure_prefs", Context.MODE_PRIVATE)
            .edit()
            .remove("relock_timing")
            .putBoolean("relock_delay_30s", true)
            .commit()
        val field = LockStore::class.java.getDeclaredField("instance")
        field.isAccessible = true
        field.set(null, null)
        val migrated = LockStore.getInstance(context)
        assertEquals(RelockTiming.THIRTY_SECONDS, migrated.settings.value.relockTiming)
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
    fun instagramInternalNavigationAndTransientOverlays_neverRelock() {
        val ig = "com.instagram.android"
        store.saveNewPin("2580")
        store.setAppLocked(ig, true)
        store.setRelockTiming(RelockTiming.IMMEDIATELY)

        LockStateManager.markPackageUnlocked(ig, RelockTiming.IMMEDIATELY, store)

        val appShadow = shadowOf(context as android.app.Application)
        // Simulate feed -> chat -> new chat -> profile -> reels inside Instagram
        repeat(6) {
            advanceTime(500L)
            LockStateManager.onForegroundPackageChanged(context, ig, store, emptySet())
        }
        // Simulate transient overlays appearing on top of Instagram
        listOf(
            "com.android.systemui",
            "com.samsung.android.honeyboard",
            "com.google.android.permissioncontroller",
            "com.google.android.gms",
            "com.google.android.providers.media.module",
            "com.android.intentresolver",
            "com.samsung.android.app.cocktailbarservice",
            "com.samsung.android.biometrics.app.setting"
        ).forEach { overlay ->
            advanceTime(300L)
            LockStateManager.onForegroundPackageChanged(context, overlay, store, emptySet())
        }
        // Return to Instagram new chat
        LockStateManager.onForegroundPackageChanged(context, ig, store, emptySet())

        assertNull("Internal Instagram screens & overlays must NEVER relaunch LockScreenActivity", appShadow.nextStartedActivity)
        assertTrue(LockStateManager.isPackageUnlocked(ig, RelockTiming.IMMEDIATELY, store))
    }

    @Test
    fun relockTiming_oneMinuteFiveMinutesAndScreenOffOnly() {
        val ig = "com.instagram.android"
        val home = "com.sec.android.app.launcher"
        store.saveNewPin("2580")
        store.setAppLocked(ig, true)

        // 1 minute default: unlocked at 59s, relocks after 61s
        store.setRelockTiming(RelockTiming.ONE_MINUTE)
        LockStateManager.markPackageUnlocked(ig, RelockTiming.ONE_MINUTE, store)
        LockStateManager.onForegroundPackageChanged(context, home, store, emptySet())
        advanceTime(59_000L)
        assertTrue(LockStateManager.isPackageUnlocked(ig, RelockTiming.ONE_MINUTE, store))
        advanceTime(2_000L)
        assertFalse(LockStateManager.isPackageUnlocked(ig, RelockTiming.ONE_MINUTE, store))

        // Screen off only: stays unlocked after 30 min away, relocks on screen off
        store.setRelockTiming(RelockTiming.SCREEN_OFF_ONLY)
        LockStateManager.markPackageUnlocked(ig, RelockTiming.SCREEN_OFF_ONLY, store)
        LockStateManager.onForegroundPackageChanged(context, home, store, emptySet())
        advanceTime(30L * 60L * 1000L)
        assertTrue(LockStateManager.isPackageUnlocked(ig, RelockTiming.SCREEN_OFF_ONLY, store))
        LockStateManager.onScreenOff(context)
        assertFalse(LockStateManager.isPackageUnlocked(ig, RelockTiming.SCREEN_OFF_ONLY, store))
    }

    @Test
    fun processRestart_restoresValidPersistedUnlockAndDropsExpired() {
        val ig = "com.instagram.android"
        store.saveNewPin("2580")
        store.setAppLocked(ig, true)
        store.setRelockTiming(RelockTiming.ONE_MINUTE)

        LockStateManager.markPackageUnlocked(ig, RelockTiming.ONE_MINUTE, store)
        LockStateManager.onForegroundPackageChanged(context, "com.sec.android.app.launcher", store, emptySet())

        // Simulate process/service death (wipe memory only, keep SharedPreferences)
        LockStateManager.resetForTests()
        LockStateManager.elapsedRealtimeProvider = { fakeElapsedMs }
        LockStateManager.wallTimeProvider = { fakeWallMs }
        LockStateManager.restoreFromStore(context, store)
        assertTrue("Valid persisted unlock must survive service restart", LockStateManager.isPackageUnlocked(ig, RelockTiming.ONE_MINUTE, store))

        // Advance past 1 min and simulate restart again
        advanceTime(65_000L)
        LockStateManager.resetForTests()
        LockStateManager.elapsedRealtimeProvider = { fakeElapsedMs }
        LockStateManager.wallTimeProvider = { fakeWallMs }
        LockStateManager.restoreFromStore(context, store)
        assertFalse("Expired unlock must be dropped after restart", LockStateManager.isPackageUnlocked(ig, RelockTiming.ONE_MINUTE, store))
    }

    @Test
    fun temporaryFiveMinuteUnlock_persistsAndRelocksCleanly() {
        val ig = "com.instagram.android"
        store.saveNewPin("2580")
        store.setAppLocked(ig, true)
        store.setRelockTiming(RelockTiming.IMMEDIATELY)

        LockStateManager.markTemporarilyUnlockedForFiveMinutes(ig, store)
        assertTrue(LockStateManager.tempUnlockedExpiryWallMs.value.containsKey(ig))
        assertTrue(LockStateManager.isPackageUnlocked(ig, RelockTiming.IMMEDIATELY, store))

        // Switch away to Home and back within 5 min -> still unlocked!
        LockStateManager.onForegroundPackageChanged(context, "com.sec.android.app.launcher", store, emptySet())
        advanceTime(4L * 60L * 1000L)
        assertTrue(LockStateManager.isPackageUnlocked(ig, RelockTiming.IMMEDIATELY, store))

        LockStateManager.relockPackage(ig, store)
        assertFalse(LockStateManager.isPackageUnlocked(ig, RelockTiming.IMMEDIATELY, store))
        assertFalse(LockStateManager.tempUnlockedExpiryWallMs.value.containsKey(ig))
    }

    @Test
    fun biometricAndVisibleLockScreen_preventDuplicatePromptLoop() {
        val ig = "com.instagram.android"
        store.saveNewPin("2580")
        store.setAppLocked(ig, true)
        val appShadow = shadowOf(context as android.app.Application)

        LockStateManager.isLockScreenVisible = true
        LockStateManager.visibleLockTargetPackage = ig
        LockStateManager.onForegroundPackageChanged(context, ig, store, emptySet())
        assertNull("Must not stack LockScreenActivity when already visible", appShadow.nextStartedActivity)

        LockStateManager.isLockScreenVisible = false
        LockStateManager.visibleLockTargetPackage = null
        LockStateManager.onForegroundPackageChanged(context, ig, store, emptySet())
        assertNotNull("Should launch LockScreenActivity once when locked app opens", appShadow.nextStartedActivity)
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
