package com.silentchaos.holdon.tiles

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.silentchaos.holdon.app.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Shared plumbing for HoldOn's Quick Settings tiles.
 *
 * A tile is the only control that is one swipe away with the phone locked and
 * in your hand, which is exactly the moment this app is for: leaving a place
 * sooner than planned, walking into a street you don't like. Anything that
 * takes unlocking, finding an icon and tapping through a screen will not be
 * used then.
 *
 * Each tile does one thing and says what state it is in. None of them can
 * raise an alert by itself — a tile starts or stops a *watch*, and every alert
 * still goes through the same check-in that a person can answer.
 */
abstract class SafetyTile : TileService() {

    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The label, state and subtitle to show right now. */
    protected abstract suspend fun describe(): TileState

    /** What a tap does. Return true if the tile should open the app instead. */
    protected abstract suspend fun onTap(): Boolean

    data class TileState(
        val active: Boolean,
        val subtitle: String
    )

    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        scope.launch {
            val openApp = runCatching { onTap() }.getOrDefault(true)
            if (openApp) openTheApp()
            refresh()
        }
    }

    override fun onTileAdded() {
        super.onTileAdded()
        refresh()
    }

    override fun onDestroy() {
        scope.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        super.onDestroy()
    }

    protected fun refresh() {
        scope.launch {
            val state = runCatching { describe() }.getOrNull() ?: return@launch
            val tile = qsTile ?: return@launch
            tile.state = if (state.active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = state.subtitle
            }
            tile.updateTile()
        }
    }

    /**
     * Android 14 refuses the old startActivityAndCollapse(Intent), so this
     * goes through a PendingIntent on new versions and the deprecated call on
     * old ones — the tile must still work on the phones this app supports.
     */
    protected fun openTheApp() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(
                    this, 0, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
