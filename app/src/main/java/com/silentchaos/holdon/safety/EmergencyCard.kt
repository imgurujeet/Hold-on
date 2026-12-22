package com.silentchaos.holdon.safety

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * What someone else sees if they pick up this phone during an alert.
 *
 * This is for the case none of the rest reaches: the person cannot act on
 * their own phone. Somebody has found them, or found the phone, and the useful
 * thing is not another notification for the owner — it is a readable card,
 * without unlocking, saying where this happened and who to ring. That works
 * with no signal, no SIM and no data, because nothing has to leave the device
 * for it to do its job.
 *
 * Shown **only while an alert is live**, and switchable off. The same card
 * standing on the lock screen all day would hand anyone who picked up the
 * phone a home location and two phone numbers, which is the opposite of a
 * safety feature.
 *
 * It is `VISIBILITY_PUBLIC` deliberately. That is the entire point of it, and
 * it is exactly why it exists for an alert and not a moment longer.
 */
object EmergencyCard {

    private const val CHANNEL = "safety_emergency_card_channel"
    private const val CARD_ID = 3103
    private const val REQUEST_CALL = 4731

    suspend fun show(
        context: Context,
        contacts: List<TrustedContact>,
        locationText: String,
        at: Long
    ) {
        val app = context.applicationContext
        if (!SafetyRepository(app).current().emergencyCardEnabled) return

        channel(app)

        val first = contacts.firstOrNull()
        val lines = buildList {
            add("This phone raised a safety alert at ${SafetyLocation.formatTime(at)}.")
            if (locationText.isNotBlank()) add("Location: $locationText")
            if (first != null) add("Please call ${first.displayName} on ${first.phoneNumber}.")
            contacts.drop(1).forEach { add("Or ${it.displayName} on ${it.phoneNumber}.") }
            if (contacts.isEmpty()) {
                add("No contact was saved. Please call local emergency services.")
            }
        }
        val text = lines.joinToString("\n")

        val builder = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("If you have found this phone")
            .setContentText(lines.getOrElse(1) { lines.first() })
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            // Readable on the lock screen: the one thing it is for.
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)

        // Dialling is left to whoever is holding the phone. The app never
        // places a call by itself.
        first?.let {
            builder.addAction(
                0, "Call ${it.displayName}",
                PendingIntent.getActivity(
                    app,
                    REQUEST_CALL,
                    Intent(Intent.ACTION_DIAL, Uri.parse("tel:${it.phoneNumber}")),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
        }

        post(app, builder)
    }

    fun hide(context: Context) {
        NotificationManagerCompat.from(context).cancel(CARD_ID)
    }

    private fun post(context: Context, builder: NotificationCompat.Builder) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        NotificationManagerCompat.from(context).notify(CARD_ID, builder.build())
    }

    private fun channel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                "Emergency card",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Shown on the lock screen during an alert, so someone who finds " +
                        "your phone can see where you are and who to call"
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
        )
    }
}
