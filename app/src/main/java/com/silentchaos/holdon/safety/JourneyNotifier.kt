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
 * The quiet notification that sits there while a journey is being watched.
 *
 * Low importance and silent on purpose: this is not an alarm, it is a receipt.
 * Its job is to make the watch visible — so nobody is ever being tracked
 * without a standing reminder on their own screen — and to put "I'm here" one
 * tap away, because the easier arriving is, the less often the clock runs out
 * on somebody who is perfectly fine.
 */
object JourneyNotifier {

    private const val JOURNEY_CHANNEL = "safety_journey_channel"
    private const val JOURNEY_ID = 3102
    private const val REQUEST_ARRIVED = 4721
    private const val REQUEST_OPEN = 4722

    fun showJourney(context: Context, journey: Journey) {
        journeyChannel(context)

        val left = RouteGuardian.minutesLeft(journey.dueAt, System.currentTimeMillis())
        val text = when {
            left > 0 -> "Due in $left min. Tap \"I'm here\" when you arrive."
            else -> "You're past the time you set."
        }

        val builder = NotificationCompat.Builder(context, JOURNEY_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Walking to ${journey.label}")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setOngoing(true)
            .setContentIntent(openApp(context))
            .addAction(
                0, "I'm here",
                PendingIntent.getBroadcast(
                    context,
                    REQUEST_ARRIVED,
                    Intent(context, RouteGuardianReceiver::class.java)
                        .setAction(RouteGuardianReceiver.ACTION_ARRIVED),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

        post(context, builder)
    }

    fun cancelJourney(context: Context) {
        NotificationManagerCompat.from(context).cancel(JOURNEY_ID)
    }

    private fun post(context: Context, builder: NotificationCompat.Builder) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        NotificationManagerCompat.from(context).notify(JOURNEY_ID, builder.build())
    }

    private fun journeyChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                JOURNEY_CHANNEL,
                "Journeys",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows while HoldOn is watching a journey, with a way to end it"
                setShowBadge(false)
            }
        )
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        REQUEST_OPEN,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}
