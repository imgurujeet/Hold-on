package com.silentchaos.holdon.auto

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Check alarms, activity transitions, and re-registration after boot/update. */
class AutoProtectionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext

        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                when (intent.action) {
                    AutoProtectionManager.ACTION_TICK -> AutoProtectionManager.onTick(app)

                    ActivityTracker.ACTION_TRANSITION ->
                        ActivityTracker.parse(intent)?.let {
                            AutoProtectionManager.onMotionChanged(app, it)
                        }

                    // Activity updates and alarms are dropped on reboot/update
                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_MY_PACKAGE_REPLACED -> AutoProtectionManager.sync(app)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
