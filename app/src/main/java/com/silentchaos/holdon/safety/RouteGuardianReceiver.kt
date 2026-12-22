package com.silentchaos.holdon.safety

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** The journey alarm, and the "I'm here" button on its notification. */
class RouteGuardianReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_ARRIVED = "com.silentchaos.holdon.action.JOURNEY_ARRIVED"
        private const val TAG = "RouteGuardian"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val action = intent.action ?: return
        val pending = goAsync()

        CoroutineScope(Dispatchers.Default).launch {
            try {
                when (action) {
                    RouteGuardianManager.ACTION_TICK -> RouteGuardianManager.onTick(app)
                    ACTION_ARRIVED -> RouteGuardianManager.end(app, JourneyOutcome.ARRIVED)
                    else -> Log.d(TAG, "Ignoring $action")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Journey action $action failed", e)
            } finally {
                pending.finish()
            }
        }
    }
}
