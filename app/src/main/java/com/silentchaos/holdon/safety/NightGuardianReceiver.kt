package com.silentchaos.holdon.safety

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Wakes [NightGuardianManager] for one decision, then goes back to sleep. */
class NightGuardianReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != NightGuardianManager.ACTION_TICK) return

        val app = context.applicationContext
        val pending = goAsync()

        CoroutineScope(Dispatchers.Default).launch {
            try {
                NightGuardianManager.onTick(app)
            } catch (e: Exception) {
                Log.w("NightGuardian", "Check failed", e)
            } finally {
                pending.finish()
            }
        }
    }
}
