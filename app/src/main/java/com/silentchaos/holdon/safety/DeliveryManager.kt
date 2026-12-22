package com.silentchaos.holdon.safety

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.telephony.TelephonyManager
import android.util.Log

/**
 * Keeps an unsent alert alive until there is a way to send it.
 *
 * The gap this fills: HoldOn composes the alert, posts a notification saying
 * it is ready, and — in a dead zone — that is the end of it. The person is in
 * trouble somewhere with no bars, the phone eventually gets a signal back in
 * their pocket, and nothing happens, because the one notification was seen and
 * swiped away twenty minutes earlier.
 *
 * So the alert is **kept**, and the phone is asked every ten minutes whether
 * anything can carry it yet. When the answer changes the notification comes
 * back, saying what is possible now. It stops once the alert has been handed
 * to a messaging app, and after six hours regardless: a notification that nags
 * for days is one that gets turned off for good.
 *
 * Nothing here sends anything. It cannot — HoldOn holds no SMS permission by
 * design. It only makes sure the user is told, at a moment when acting is
 * actually possible.
 */
object DeliveryManager {

    private const val TAG = "AlertDelivery"
    const val ACTION_RETRY = "com.silentchaos.holdon.action.DELIVERY_RETRY"
    private const val REQUEST_CODE = 3501

    /** Called when an alert has just been composed. */
    suspend fun hold(context: Context, alert: PendingAlert) {
        val app = context.applicationContext
        SafetyRepository(app).savePendingAlert(alert)
        scheduleRetry(app, System.currentTimeMillis() + AlertDelivery.RETRY_EVERY_MS)
    }

    /** The user has opened a messaging app with it. Stop nudging. */
    suspend fun handedOff(context: Context) {
        val app = context.applicationContext
        SafetyRepository(app).markAlertHandedOff()
        cancel(app)
        EmergencyCard.hide(app)
    }

    /** The user answered safe, or cleared the alert. Nothing is pending. */
    suspend fun clear(context: Context) {
        val app = context.applicationContext
        SafetyRepository(app).savePendingAlert(null)
        cancel(app)
        EmergencyCard.hide(app)
    }

    /** The retry alarm: has anything changed? */
    suspend fun onRetry(context: Context) {
        val app = context.applicationContext
        val repository = SafetyRepository(app)
        val pending = repository.currentPendingAlert()
        val now = System.currentTimeMillis()

        if (!AlertDelivery.shouldKeepRetrying(pending, now)) {
            cancel(app)
            return
        }

        val path = currentPath(app)
        if (path != AlertDelivery.Path.NONE) {
            // Something can carry it now, which it could not before. Come back
            // to the top of the shade and say so.
            Log.d(TAG, "A way out appeared: $path")
            CheckInNotifier.showAlertStillWaiting(app, pending!!, path)
        }

        scheduleRetry(app, now + AlertDelivery.RETRY_EVERY_MS)
    }

    /**
     * What this phone can do right now.
     *
     * READ_PHONE_STATE is not held, and is not needed: SIM presence and the
     * data path are both readable without it.
     */
    fun currentPath(context: Context): AlertDelivery.Path {
        val app = context.applicationContext
        return AlertDelivery.pathFor(
            hasSim = hasSim(app),
            hasService = hasService(app),
            hasInternet = hasInternet(app)
        )
    }

    private fun hasSim(context: Context): Boolean = try {
        val telephony = context.getSystemService(TelephonyManager::class.java)
        telephony?.simState == TelephonyManager.SIM_STATE_READY
    } catch (e: Exception) {
        Log.w(TAG, "Could not read the SIM state", e)
        false
    }

    /**
     * Whether a call or text could actually go out.
     *
     * Without READ_PHONE_STATE the service state itself is off limits, so this
     * uses what is visible: a cellular transport the system considers usable.
     * It can be wrong in one direction — data roaming off while texts still
     * work — and that direction is the safe one, since it offers "share it
     * another way" rather than hiding the alert.
     */
    private fun hasService(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    }

    private fun hasInternet(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    @SuppressLint("MissingPermission")
    private fun scheduleRetry(context: Context, atMillis: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        try {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, retryIntent(context))
        } catch (e: SecurityException) {
            Log.w(TAG, "Could not schedule the retry", e)
        }
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(retryIntent(context))
    }

    private fun retryIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, DeliveryReceiver::class.java).setAction(ACTION_RETRY),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    @Suppress("unused")
    private val sdkGuard = Build.VERSION.SDK_INT
}
