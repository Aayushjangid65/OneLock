package com.example.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.service.quicksettings.PendingIntentActivityWrapper
import androidx.core.service.quicksettings.TileServiceCompat
import com.example.core.LockStateManager
import com.example.core.LockStore
import com.example.ui.lock.LockScreenActivity

/**
 * Quick Settings tile labeled "Lock now". Tapping it immediately clears all temporary
 * unlocks, stops any playing unlock song, locks OneLock's settings session, and locks
 * the foreground app right away if it is in the locked list.
 */
class LockNowTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTileUi(subtitle = null)
    }

    override fun onClick() {
        super.onClick()
        val store = LockStore.getInstance(this)
        val fg = LockStateManager.currentForegroundPackage

        updateTileUi(subtitle = "All locked")

        if (store.settings.value.isPinSet && fg != null && fg != packageName && store.isAppLocked(fg)) {
            LockStateManager.clearAllUnlocksAndStopAudio(this, store)
            LockStateManager.lockMainSession()
            val intent = Intent(this, LockScreenActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                putExtra(LockScreenActivity.EXTRA_TARGET_PACKAGE, fg)
            }
            val wrapper = PendingIntentActivityWrapper(
                this,
                1001,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT,
                false
            )
            runCatching { TileServiceCompat.startActivityAndCollapse(this, wrapper) }
        } else {
            LockStateManager.lockAllNow(this)
        }
    }

    private fun updateTileUi(subtitle: String?) {
        val tile = qsTile ?: return
        val store = LockStore.getInstance(this)
        val lockedCount = store.settings.value.lockedPackages.size
        tile.state = if (store.settings.value.isPinSet) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Lock now"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = subtitle ?: if (lockedCount == 0) "No apps locked" else "$lockedCount protected"
        }
        tile.updateTile()
    }
}
