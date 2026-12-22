package com.silentchaos.holdon.safety

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.silentchaos.holdon.app.MainActivity

/**
 * The check-in and escalation notifications.
 *
 * "Discreet" from the spec is taken literally: a check-in looks like an ordinary
 * notification with two buttons. It does not take over the screen, it does not
 * sound an alarm, and it says nothing that would be awkward for a stranger to
 * read over a shoulder.
 */
object CheckInNotifier {

    private const val CHECK_IN_CHANNEL = "safety_check_in_channel"
    private const val ALERT_CHANNEL = "safety_alert_channel"
    private const val CHECK_IN_ID = 3201
    private const val ESCALATION_ID = 3202
    private const val INFO_ID = 3203

    private const val REQUEST_SAFE = 4711
    private const val REQUEST_HELP = 4712
    private const val REQUEST_NOT_TONIGHT = 4713
    private const val REQUEST_SHARE = 4714
    private const val REQUEST_OPEN = 4713
    private const val REQUEST_SEND = 4714

    // ------------------------------------------------------------------
    // Level 2
    // ------------------------------------------------------------------

    fun showCheckIn(
        context: Context,
        session: CheckInSession,
        settings: SafetySettings,
        isTest: Boolean
    ) {
        checkInChannel(context)
        val minutes = settings.checkInTimeoutMinutes
        val title = if (isTest) "Test check-in" else "Everything OK?"
        val reason = session.checkInReason.message

        val text = if (settings.escalationEnabled) {
            "$reason. Tap \"I'm safe\" within $minutes min, or your trusted contacts " +
                    "will be told."
        } else {
            "$reason. Escalation is off, so nobody will be contacted either way."
        }

        val builder = NotificationCompat.Builder(context, CHECK_IN_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            // Not dismissible by swipe: a missed check-in is the whole point.
            .setOngoing(true)
            .setContentIntent(openApp(context))
            .addAction(
                0, "I'm safe",
                broadcast(context, CheckInReceiver.ACTION_SAFE, REQUEST_SAFE)
            )
            .addAction(
                0, "I need help",
                broadcast(context, CheckInReceiver.ACTION_NEED_HELP, REQUEST_HELP)
            )

        // Only Night Guardian asks unprompted, so only its questions can be
        // told to stop. A test or a journey check-in has nothing to silence.
        if (session.checkInReason == CheckInReason.LEFT_SAFE_AREA && !isTest) {
            builder.addAction(
                0, "Not tonight",
                broadcast(context, CheckInReceiver.ACTION_NOT_TONIGHT, REQUEST_NOT_TONIGHT)
            )
        }

        post(context, CHECK_IN_ID, builder)
    }

    fun cancelCheckIn(context: Context) {
        NotificationManagerCompat.from(context).cancel(CHECK_IN_ID)
    }

    // ------------------------------------------------------------------
    // Level 3
    // ------------------------------------------------------------------

    /**
     * The alert is **composed, not sent**. HoldOn does not hold the SMS
     * permission, so the last step is the user's tap — and this notification
     * says exactly that rather than implying anyone has been reached.
     */
    fun showEscalation(
        context: Context,
        contacts: List<TrustedContact>,
        reason: CheckInReason,
        path: AlertDelivery.Path = AlertDelivery.Path.SMS,
        message: String = ""
    ) {
        alertChannel(context)
        val names = contacts.joinToString(" and ") { it.displayName }

        // What to say depends on what this phone can actually do. Offering
        // "open your messaging app and send it" on a phone with no SIM reads
        // as a working instruction, and the person stops looking for another
        // way out at the moment that matters most.
        val text = when (path) {
            AlertDelivery.Path.SMS ->
                "You didn't answer the check-in. An alert for $names is ready — " +
                        "tap to open your messaging app and send it."
            else -> AlertDelivery.detail(path, contacts.size)
        }

        val builder = NotificationCompat.Builder(context, ALERT_CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(AlertDelivery.headline(path))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setContentIntent(sendAlert(context))

        when (path) {
            AlertDelivery.Path.SMS ->
                builder.addAction(0, "Open and send", sendAlert(context))

            // Online but no cellular path: whatever messaging app they have
            // can carry it, so hand it to the share sheet.
            AlertDelivery.Path.SHARE_ONLY ->
                builder.addAction(0, "Send another way", share(context, message))

            // Nothing can go out. The honest action is the one that works
            // without any network at all.
            AlertDelivery.Path.NONE ->
                builder.addAction(0, "Open and send", sendAlert(context))
        }

        post(context, ESCALATION_ID, builder)
    }

    /**
     * Brought back when a way out appears that did not exist when the alert
     * was composed — the dead-zone case, where the one notification was seen
     * and swiped away twenty minutes before the signal returned.
     */
    fun showAlertStillWaiting(
        context: Context,
        pending: PendingAlert,
        path: AlertDelivery.Path
    ) {
        alertChannel(context)
        val text = "Your alert from ${SafetyLocation.formatTime(pending.composedAt)} still " +
                "hasn't gone out. " + AlertDelivery.detail(path, pending.contactCount)

        val builder = NotificationCompat.Builder(context, ALERT_CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("Alert still waiting to be sent")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setContentIntent(sendAlert(context))
            .addAction(
                0,
                if (path == AlertDelivery.Path.SHARE_ONLY) "Send another way" else "Open and send",
                if (path == AlertDelivery.Path.SHARE_ONLY) {
                    share(context, pending.message)
                } else {
                    sendAlert(context)
                }
            )

        post(context, ESCALATION_ID, builder)
    }

    /** Any app the person already has: WhatsApp over Wi-Fi, email, anything. */
    private fun share(context: Context, message: String): PendingIntent {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, message)
        return PendingIntent.getActivity(
            context,
            REQUEST_SHARE,
            Intent.createChooser(send, "Send your alert")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun cancelEscalation(context: Context) {
        NotificationManagerCompat.from(context).cancel(ESCALATION_ID)
    }

    fun showNoContacts(context: Context) {
        alertChannel(context)
        val text = "You didn't answer the check-in, and there's no trusted contact to tell. " +
                "Add one so HoldOn can reach someone next time."
        val builder = NotificationCompat.Builder(context, ALERT_CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("Nobody to alert")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
        post(context, INFO_ID, builder)
    }

    // ------------------------------------------------------------------
    // Plumbing
    // ------------------------------------------------------------------

    private fun post(context: Context, id: Int, builder: NotificationCompat.Builder) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            // Protection Health already reports this as a blocking problem.
            return
        }
        NotificationManagerCompat.from(context).notify(id, builder.build())
    }

    private fun checkInChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        manager(context).createNotificationChannel(
            NotificationChannel(
                CHECK_IN_CHANNEL,
                "Safety check-ins",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Asks whether you're OK, and lets you answer with one tap"
                setShowBadge(true)
            }
        )
    }

    private fun alertChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        manager(context).createNotificationChannel(
            NotificationChannel(
                ALERT_CHANNEL,
                "Safety alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Shown when an alert to your trusted contacts is ready to send"
            }
        )
    }

    private fun manager(context: Context) =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun broadcast(context: Context, action: String, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(context, CheckInReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        REQUEST_OPEN,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun sendAlert(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        REQUEST_SEND,
        Intent(context, SendAlertActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}
