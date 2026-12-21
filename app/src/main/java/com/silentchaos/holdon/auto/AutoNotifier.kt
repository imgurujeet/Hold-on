package com.silentchaos.holdon.auto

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

object AutoNotifier {

    private const val CHANNEL_ID = "auto_protection_channel"
    private const val NOTIFICATION_ID = 2101
    private const val REQUEST_OPEN = 4501
    private const val REQUEST_START = 4502

    fun showArmed(context: Context, reason: String) = post(
        context,
        title = "Auto protection turned on",
        // Turning it off goes through the app's normal (authenticated) disarm,
        // so a thief can't switch it off from the notification shade.
        text = "$reason. Open HoldOn to turn it off. Auto mode will pause for a while after you do."
    )

    fun showDisarmed(context: Context) = post(
        context,
        title = "Auto protection turned off",
        text = "The crowd has cleared."
    )

    fun showTapToStart(context: Context, startIntent: Intent, reason: String) {
        val start = PendingIntent.getForegroundService(
            context,
            REQUEST_START,
            startIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        post(
            context,
            title = "Busy place detected",
            text = "$reason. Android didn't let HoldOn turn protection on by itself.",
            action = NotificationCompat.Action(0, "Turn on", start)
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

        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Auto protection",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "When auto protection turns on or off" }
        )

        val open = PendingIntent.getActivity(
            context,
            REQUEST_OPEN,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .apply { action?.let { addAction(it) } }
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }
}
