package com.silentchaos.holdon.safety

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Handles the check-in timeout alarm and the notification buttons.
 *
 * Everything it does is funnelled into [CheckInManager], which owns the rules —
 * the receiver only decides *which* question to ask.
 */
class CheckInReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_SAFE = "com.silentchaos.holdon.action.CHECK_IN_SAFE"
        const val ACTION_NEED_HELP = "com.silentchaos.holdon.action.CHECK_IN_HELP"
        const val ACTION_CANCEL = "com.silentchaos.holdon.action.CHECK_IN_CANCEL"
        const val ACTION_NOT_TONIGHT = "com.silentchaos.holdon.action.CHECK_IN_NOT_TONIGHT"
        private const val TAG = "CheckInReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val action = intent.action ?: return
        val pending = goAsync()

        CoroutineScope(Dispatchers.Default).launch {
            try {
                when (action) {
                    CheckInManager.ACTION_TIMEOUT -> CheckInManager.onTimeout(app)
                    ACTION_SAFE -> CheckInManager.markSafe(app)
                    ACTION_CANCEL -> CheckInManager.cancel(app)
                    ACTION_NEED_HELP -> CheckInManager.requestHelp(app)
                    ACTION_NOT_TONIGHT -> CheckInManager.notTonight(app)
                    else -> Log.d(TAG, "Ignoring $action")
                }
            } catch (e: Exception) {
                // A crash here would be invisible to the user and could leave a
                // check-in open forever, so it is logged rather than thrown.
                Log.e(TAG, "Check-in action $action failed", e)
            } finally {
                pending.finish()
            }
        }
    }
}
