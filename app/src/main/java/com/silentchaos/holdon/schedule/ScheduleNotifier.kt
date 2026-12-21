package com.silentchaos.holdon.schedule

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
import com.silentchaos.holdon.R
import com.silentchaos.holdon.app.MainActivity
import java.time.format.DateTimeFormatter

object ScheduleNotifier {

    private const val CHANNEL_ID = "schedule_channel"
    private const val NOTIFICATION_ID = 2001
    private const val REQUEST_OPEN_APP = 4301
    private const val REQUEST_START_NOW = 4302

    fun showStarted(context: Context, window: ScheduleWindow) = post(
        context,
        title = "Pickpocket protection on",
        text = "${window.schedule.displayName()} · until ${window.end.hhmm()}"
    )

    fun showEnded(context: Context) = post(
        context,
        title = "Scheduled protection ended",
        text = "Pickpocket protection was turned off at the end of the window"
    )

    fun showEndedStillOn(context: Context) = post(
        context,
        title = "Schedule window ended",
        text = "Protection is still on. Disarm it in the app when you're ready."
    )

    fun showSkippedCharging(context: Context, window: ScheduleWindow) = post(
        context,
        title = "Scheduled protection skipped",
        text = "Your phone is charging. Unplug it and start protection from the app " +
                "(window ends ${window.end.hhmm()})."
    )

    fun showTapToStart(context: Context, window: ScheduleWindow) {
        // Starting a foreground service from a notification tap is always allowed
        val startNow = PendingIntent.getForegroundService(
            context,
            REQUEST_START_NOW,
            ScheduleManager.startIntent(context, window.schedule),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        post(
            context,
            title = "Start scheduled protection?",
            text = "${window.schedule.displayName()} is active until ${window.end.hhmm()}. " +
                    "Android didn't let HoldOn start it automatically.",
            action = NotificationCompat.Action(0, "Start now", startNow)
        )
    }

    private fun post(
        context: Context,
        title: String,
        text: String,
        action: NotificationCompat.Action? = null
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return

        createChannel(context)

        val openApp = PendingIntent.getActivity(
            context,
            REQUEST_OPEN_APP,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .apply { action?.let { addAction(it) } }
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    private fun createChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Scheduled protection",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "When scheduled pickpocket protection starts or ends" }
        )
    }

    private fun java.time.ZonedDateTime.hhmm(): String =
        format(DateTimeFormatter.ofPattern("HH:mm"))
}
