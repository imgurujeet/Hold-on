package com.silentchaos.holdon.safety

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Brings Smart Safety back after a reboot or an app update.
 *
 * This is possible only because [SafetyMonitorService] is typed `location`:
 * Android 15 forbids BOOT_COMPLETED receivers from starting `dataSync`,
 * `camera`, `mediaPlayback`, `phoneCall`, `mediaProjection` and `microphone`
 * services, which is exactly why the anti-theft service has to ask the user with
 * a notification instead of resuming itself.
 */
class SafetyBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> Unit
            else -> return
        }

        val app = context.applicationContext
        val pending = goAsync()

        CoroutineScope(Dispatchers.Default).launch {
            try {
                // sync() re-reads the master switch and re-checks permissions,
                // so a revoked permission can't resurrect a service that would
                // immediately be refused.
                val result = SmartSafetyController.sync(app)
                Log.d("SafetyBootReceiver", "Smart Safety after boot: $result")
            } finally {
                pending.finish()
            }
        }
    }
}
