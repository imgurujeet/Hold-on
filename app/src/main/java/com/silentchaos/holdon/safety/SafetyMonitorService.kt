package com.silentchaos.holdon.safety

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.silentchaos.holdon.app.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Smart Safety's own foreground service.
 *
 * Why a second service instead of extending [com.silentchaos.holdon.engine.SecurityEngineService]:
 *
 *  - That service is declared `mediaPlayback`, which cannot legally cover
 *    location, microphone or camera work. Smart Safety needs `location` now and
 *    `microphone`/`camera` later for the Evidence Vault.
 *  - Android 15 blocks starting a `mediaPlayback` service from a BOOT_COMPLETED
 *    receiver; `location` is exempt, so Smart Safety can resume after a reboot
 *    on its own while the anti-theft service cannot.
 *  - Keeping new safety code out of the alarm's process path means a crash here
 *    can never take the anti-theft alarm down with it.
 *
 * Phase 1 is the lifecycle only: it starts, shows an honest ongoing
 * notification, exposes [isRunning] and stops cleanly. Geofences (Phase 3) and
 * journey monitoring (Phase 5) hang off this same service rather than adding
 * more of them.
 */
class SafetyMonitorService : Service() {

    companion object {
        private const val TAG = "SafetyMonitor"
        private const val CHANNEL_ID = "smart_safety_channel"
        private const val NOTIFICATION_ID = 3101
        private const val REQUEST_OPEN = 4601

        const val ACTION_START = "com.silentchaos.holdon.action.SAFETY_START"
        const val ACTION_STOP = "com.silentchaos.holdon.action.SAFETY_STOP"

        /**
         * Owned by the service itself, so nothing has to *infer* whether
         * monitoring is running. Protection Health reads this and nothing else.
         */
        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stop()
                return START_NOT_STICKY
            }
            // A null intent means the system restarted us after a kill. Smart
            // Safety's master switch is persisted, so carrying on is correct —
            // SmartSafetyController re-checks permissions on next app launch.
            else -> start()
        }
        return START_STICKY
    }

    private fun start() {
        if (_isRunning.value) {
            // Already up: just refresh the notification text.
            notificationManager().notify(NOTIFICATION_ID, buildNotification())
            return
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    buildNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(NOTIFICATION_ID, buildNotification())
            }
        } catch (e: SecurityException) {
            // A location-typed foreground service needs the location permission
            // at start time. SmartSafetyController checks first, but the user
            // can revoke it between the check and here.
            Log.w(TAG, "Location permission missing, monitor not started", e)
            _isRunning.value = false
            stopSelf()
            return
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Not allowed to start a foreground service right now", e)
            _isRunning.value = false
            stopSelf()
            return
        }

        _isRunning.value = true
        Log.d(TAG, "Smart Safety monitor started")
    }

    private fun stop() {
        _isRunning.value = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        Log.d(TAG, "Smart Safety monitor stopped")
    }

    override fun onDestroy() {
        _isRunning.value = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // ------------------------------------------------------------------
    // Notification
    // ------------------------------------------------------------------

    private fun notificationManager() =
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun buildNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notificationManager().createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Smart Safety",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shown while Smart Safety is watching over a journey or schedule"
                }
            )
        }

        val open = PendingIntent.getActivity(
            this,
            REQUEST_OPEN,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Smart Safety is on")
            .setContentText("Watching over you. Nothing is shared unless you ask or miss a check.")
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(open)
            .build()
    }
}
