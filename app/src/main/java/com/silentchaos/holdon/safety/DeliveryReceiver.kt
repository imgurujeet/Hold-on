package com.silentchaos.holdon.safety

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Wakes [DeliveryManager] to ask whether an unsent alert can go out yet. */
class DeliveryReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DeliveryManager.ACTION_RETRY) return
        val app = context.applicationContext
        val pending = goAsync()

        CoroutineScope(Dispatchers.Default).launch {
            try {
                DeliveryManager.onRetry(app)
            } catch (e: Exception) {
                Log.w("AlertDelivery", "Retry failed", e)
            } finally {
                pending.finish()
            }
        }
    }
}
